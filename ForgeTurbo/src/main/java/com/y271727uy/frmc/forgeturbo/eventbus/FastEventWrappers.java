package com.y271727uy.frmc.forgeturbo.eventbus;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;

/**
 * {@code ModLauncherFactory.createWrapper(Method)} 的快速路径：给 {@code @SubscribeEvent} 方法生成监听器类。
 * <p>
 * 原逻辑用 {@code Class.forName} 让 TransformingClassLoader 去加载一个不存在的类名，空类跑完整条变换链后
 * 由 eventbus 的启动插件调用 {@code ClassLoaderFactory.transformNode} 填进调用代码，每个约 1.6 ms，启动时有两千多个。
 * 这里直接调用同一个 {@code transformNode} 生成同样的类，用 {@code Lookup.defineClass} 定义进监听器所在的包
 * （同一个加载器、同一个模块、同一个类名），不经过变换链。生成的类与原来相同，运行时性能不变。
 * <p>
 * 只处理声明类由 TransformingClassLoader 加载的方法；其余情况、任何失败都返回 null，走原逻辑。
 * 核心看不到 eventbus 的类（它在 MC-BOOTSTRAP 层），所以全部通过反射调用；eventbus 是 open module。
 * <p>
 * 用 {@code apply(null, null)} 关闭：注销钩子并返回统计（由 FRMC 在 mod 加载完成时调用）。
 */
public final class FastEventWrappers implements BiFunction<Object, Object, Object> {
    public static final String HOOK_KEY = Hooks.PREFIX + "eventbus.createWrapper";
    private static final String GAME_LOADER = "cpw.mods.modlauncher.TransformingClassLoader";

    private final ConcurrentHashMap<Method, Class<?>> defined = new ConcurrentHashMap<>();
    private final AtomicLong fast = new AtomicLong();
    private final AtomicLong fallback = new AtomicLong();
    private final AtomicLong nanos = new AtomicLong();
    private final AtomicLong genNanos = new AtomicLong();
    private final AtomicLong lookupNanos = new AtomicLong();
    private final AtomicLong defineNanos = new AtomicLong();
    private volatile boolean broken;
    private volatile boolean closed;

    private volatile Reflection reflection;
    /** 测试里没有 TransformingClassLoader：允许任意加载器。 */
    private final boolean anyLoader;

    public FastEventWrappers() {
        this(false);
    }

    FastEventWrappers(boolean anyLoader) {
        this.anyLoader = anyLoader;
    }

    /** eventbus 侧要用到的反射入口；第一次调用时按工厂类解析一次。 */
    private record Reflection(Method uniqueName, Method transformNode, Constructor<?> classNode,
                              Constructor<?> classWriter, Method accept, Method toByteArray) {
        static Reflection resolve(Class<?> factoryClass) throws ReflectiveOperationException {
            Class<?> base = factoryClass;
            Method transform = null;
            while (base != null && transform == null) {
                for (Method m : base.getDeclaredMethods()) {
                    if (m.getName().equals("transformNode") && m.getParameterCount() == 3
                            && m.getParameterTypes()[0] == String.class && m.getParameterTypes()[1] == Method.class) {
                        transform = m;
                    }
                }
                base = base.getSuperclass();
            }
            if (transform == null) {
                throw new NoSuchMethodException("transformNode");
            }
            transform.setAccessible(true);
            Class<?> nodeType = transform.getParameterTypes()[2];
            ClassLoader asmLoader = nodeType.getClassLoader();
            Class<?> visitorType = Class.forName("org.objectweb.asm.ClassVisitor", false, asmLoader);
            Class<?> writerType = Class.forName("org.objectweb.asm.ClassWriter", false, asmLoader);
            Method uniqueName = factoryClass.getMethod("getUniqueName", Method.class);
            uniqueName.setAccessible(true);
            return new Reflection(uniqueName, transform, nodeType.getConstructor(),
                    writerType.getConstructor(int.class), nodeType.getMethod("accept", visitorType),
                    writerType.getMethod("toByteArray"));
        }
    }

    @Override
    public Object apply(Object factory, Object method) {
        if (factory == null && method == null) {
            return close();
        }
        if (broken || closed || !(method instanceof Method m)) {
            return null;
        }
        ClassLoader loader = m.getDeclaringClass().getClassLoader();
        if (!anyLoader && (loader == null || !GAME_LOADER.equals(loader.getClass().getName()))) {
            fallback.incrementAndGet();
            return null;
        }
        long start = System.nanoTime();
        try {
            Class<?> c = defined.computeIfAbsent(m, k -> define(factory, k));
            if (c != null) {
                fast.incrementAndGet();
            } else {
                fallback.incrementAndGet();
            }
            return c;
        } finally {
            nanos.addAndGet(System.nanoTime() - start);
        }
    }

    private Class<?> define(Object factory, Method m) {
        try {
            Reflection r = reflection;
            if (r == null) {
                r = Reflection.resolve(factory.getClass());
                reflection = r;
            }
            long t0 = System.nanoTime();
            String name = (String) r.uniqueName().invoke(factory, m);
            Object node = r.classNode().newInstance();
            r.transformNode().invoke(null, name, m, node);
            Object writer = r.classWriter().newInstance(0);
            r.accept().invoke(node, writer);
            byte[] bytes = (byte[]) r.toByteArray().invoke(writer);
            long t1 = System.nanoTime();
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(m.getDeclaringClass(), MethodHandles.lookup());
            long t2 = System.nanoTime();
            Class<?> c = lookup.defineClass(bytes);
            long t3 = System.nanoTime();
            genNanos.addAndGet(t1 - t0);
            lookupNanos.addAndGet(t2 - t1);
            defineNanos.addAndGet(t3 - t2);
            return c;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // 类名冲突（原逻辑也会复用同名类）、模块不开放等：走原逻辑
            if (reflection == null) {
                broken = true;
                ForgeTurboCore.log("event wrapper fast path disabled: " + e);
            }
            return null;
        }
    }

    private String close() {
        closed = true;
        Hooks.unregister(HOOK_KEY, this);
        String report = report();
        ForgeTurboCore.log(report);
        return report;
    }

    public String report() {
        return String.format("event listener wrappers: %d defined directly, %d via TransformingClassLoader (%d ms in fast path: generate %d, lookup %d, define %d)%s",
                fast.get(), fallback.get(), nanos.get() / 1_000_000, genNanos.get() / 1_000_000,
                lookupNanos.get() / 1_000_000, defineNanos.get() / 1_000_000, broken ? ", fast path broken" : "");
    }
}
