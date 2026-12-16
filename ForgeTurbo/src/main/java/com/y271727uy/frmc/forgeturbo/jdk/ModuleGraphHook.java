package com.y271727uy.frmc.forgeturbo.jdk;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;

import java.lang.module.ResolvedModule;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link ModuleGraphPatch} 注入到 {@code Resolver.makeGraph} 的钩子，以 {@link Map} 接口被调用（注入代码不分支）：
 * <ul>
 *   <li>{@code put(g1, g2)}：传播循环开始前。对每个自动模块 m1，原循环最终只会给它的 reads 加上“它自己”
 *       （当且仅当 m1 出现在某个 transitive 集合里）——前提是所有 transitive 目标本来就在它的 reads 里。
 *       逐个验证这个前提，成立的就直接补上结果，并把 reads 暂时换成空集让循环跳过；不成立的不动，照原样算。</li>
 *   <li>{@code remove(g1)}：返回前，把暂存的 reads 放回原键（不改变 g1 的结构和遍历顺序）。</li>
 * </ul>
 * 任何异常都吞掉且不留半改状态：先算完全部结果，再统一改。
 */
public final class ModuleGraphHook extends AbstractMap<Object, Object> {
    public static final String HOOK_KEY = Hooks.PREFIX + "module.makeGraph";

    private static volatile ModuleGraphHook instance;

    /** 每个正在计算的 g1 暂存的 (模块, 原 reads)。 */
    private final Map<Object, List<Object[]>> pending = Collections.synchronizedMap(new IdentityHashMap<>());
    private int graphs;
    private int skipped;
    private int total;
    private long nanos;

    static void registerHook() {
        ModuleGraphHook hook = new ModuleGraphHook();
        instance = hook;
        Hooks.register(HOOK_KEY, hook);
    }

    static void unregisterHook() {
        ModuleGraphHook hook = instance;
        if (hook != null) {
            Hooks.unregister(HOOK_KEY, hook);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public Object put(Object key, Object value) {
        try {
            long start = System.nanoTime();
            Map<ResolvedModule, Set<ResolvedModule>> g1 = (Map<ResolvedModule, Set<ResolvedModule>>) key;
            Map<ResolvedModule, Set<ResolvedModule>> g2 = (Map<ResolvedModule, Set<ResolvedModule>>) value;
            List<Object[]> plan = plan(g1, g2);
            if (!plan.isEmpty()) {
                pending.put(g1, plan);
                for (Object[] p : plan) {
                    ResolvedModule m1 = (ResolvedModule) p[0];
                    Set<ResolvedModule> reads = (Set<ResolvedModule>) p[1];
                    if ((Boolean) p[2]) {
                        reads.add(m1);
                    }
                    g1.put(m1, Collections.emptySet());
                }
            }
            synchronized (this) {
                graphs++;
                skipped += plan.size();
                total += g1.size();
                nanos += System.nanoTime() - start;
            }
        } catch (Throwable t) {
            ForgeTurboCore.log("moduleGraph hook failed, original propagation used: " + t);
        }
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Object remove(Object key) {
        List<Object[]> plan = pending.remove(key);
        if (plan != null) {
            Map<ResolvedModule, Set<ResolvedModule>> g1 = (Map<ResolvedModule, Set<ResolvedModule>>) key;
            for (Object[] p : plan) {
                g1.put((ResolvedModule) p[0], (Set<ResolvedModule>) p[1]);
            }
            report();
        }
        return null;
    }

    /**
     * 算出哪些自动模块可以跳过：每项为 {模块, 它的 reads, 是否要加“读自己”}。只读不改。
     * <p>
     * 原循环给 m1 增加的只能是某个 transitive 集合里的模块（targets），并且只经由 m1 读的模块 m2 的 g2(m2)。
     * 若 g2 的每个键（除 m1）都已在 reads 里、targets 除 m1 外也都在 reads 里，那么原循环对 m1 的唯一结果就是：
     * m1 ∈ targets 时加上 m1。g2(m1) 本身不含 m1（自动模块只 transitive 其他模块），所以不会因自身成立。
     */
    static List<Object[]> plan(Map<ResolvedModule, Set<ResolvedModule>> g1, Map<ResolvedModule, Set<ResolvedModule>> g2) {
        Set<ResolvedModule> targets = new HashSet<>();
        Set<Set<ResolvedModule>> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Set<ResolvedModule> s : g2.values()) {
            if (seen.add(s)) {
                targets.addAll(s);
            }
        }
        List<Object[]> plan = new ArrayList<>();
        for (Map.Entry<ResolvedModule, Set<ResolvedModule>> e : g1.entrySet()) {
            ResolvedModule m1 = e.getKey();
            if (!m1.reference().descriptor().isAutomatic()) {
                continue;
            }
            Set<ResolvedModule> reads = e.getValue();
            Set<ResolvedModule> own = g2.get(m1);
            if (own != null && own.contains(m1)) {
                continue;
            }
            if (!containsAllExcept(reads, g2.keySet(), m1) || !containsAllExcept(reads, targets, m1)) {
                continue;
            }
            plan.add(new Object[]{m1, reads, targets.contains(m1) && !reads.contains(m1)});
        }
        return plan;
    }

    private static boolean containsAllExcept(Set<ResolvedModule> reads, Set<ResolvedModule> required, ResolvedModule self) {
        for (ResolvedModule m : required) {
            if (!m.equals(self) && !reads.contains(m)) {
                return false;
            }
        }
        return true;
    }

    private synchronized void report() {
        Hooks.report("moduleGraph", "moduleGraph: " + graphs + " graphs, skipped propagation for "
                + skipped + "/" + total + " modules, hook " + nanos / 1_000_000 + " ms");
    }

    @Override
    public Set<Entry<Object, Object>> entrySet() {
        return Collections.emptySet();
    }
}
