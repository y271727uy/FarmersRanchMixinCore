package com.y271727uy.FRMC.integration.jasione;

import com.y271727uy.FRMC.integration.jasione.client.JasioneGuardClient;
import cpw.mods.modlauncher.Launcher;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.forgespi.language.ModFileScanData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 只检查、不改行为：核对 Jasione 的 {@code Enum#values()} 缓存是否还和枚举的真实常量一致。
 *
 * <p>Jasione 为每个被优化的枚举 {@code E} 生成 {@code me.decce.jasione.cached.E}，在它第一次被调用时
 * 把 {@code E.getEnumConstants()} 的一份拷贝存进 {@code public static VALUES}，之后所有被改写的调用点
 * 共用这一份。两种情况会让它和真实值不一致：
 * <ul>
 *   <li>某个模组在缓存生成之后才往枚举里加常量：被优化的代码永远看不到新常量；</li>
 *   <li>某段代码改了这份共享数组：Jasione 的逃逸分析误判。</li>
 * </ul>
 *
 * <p>候选枚举直接取 Forge 启动时已扫描的类信息（含 Minecraft 本体），不额外读 jar。
 * 只核对已经初始化过的缓存类；没初始化说明从没被调用过，不可能过期，而主动读取会让 Jasione 提前拍快照。
 *
 * <p>"是否已初始化"没有公开 API：Java 17–21 用 {@code Unsafe.shouldBeInitialized}；它在 Java 22 被删除，
 * 之后改用 {@code Unsafe.staticFieldBase/staticFieldOffset/getObject} 直接读 {@code VALUES}（不触发类初始化，
 * 未初始化时为 null）。后者在 Java 24+ 会由 JDK 打印一次弃用警告，可加 JVM 参数
 * {@code --sun-misc-unsafe-memory-access=allow} 关掉；将来 JDK 真删掉时本检查会自动停用。
 *
 * <p><b>定位：仅供诊断，默认关闭。</b>依赖 {@code sun.misc.Unsafe} 是有意接受的取舍：这里只读、不写，
 * 出错只会让检查停用，不影响游戏；它不是常驻功能，排查"Jasione 是否让某个模组的枚举内容失效"时临时打开即可。
 * 不要把它扩展成会修复或改写 Jasione 缓存的功能。
 */
public final class JasioneSnapshotGuard {
    private static final Logger LOGGER = LoggerFactory.getLogger("FRMC-JasioneGuard");
    private static final String CACHE_PREFIX = "me.decce.jasione.cached.";
    private static final int CHAT_NAME_LIMIT = 5;

    private static volatile List<String> candidates;
    private static Object unsafe;
    /** Java 17–21。 */
    private static Method shouldBeInitialized;
    /** Java 22+ 的后备方案。 */
    private static Method staticFieldBase;
    private static Method staticFieldOffset;
    private static Method getObject;

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    private static final List<String> PENDING_CHAT = Collections.synchronizedList(new ArrayList<>());

    private JasioneSnapshotGuard() {
    }

    public static void register(IEventBus modEventBus) {
        if (!JasioneGuardConfig.enabled()) {
            return;
        }
        if (!jasionePresent()) {
            LOGGER.info("Jasione snapshot guard is enabled but Jasione is not installed; nothing to check");
            return;
        }
        if (!initUnsafe()) {
            return;
        }
        modEventBus.addListener(EventPriority.LOWEST, (FMLLoadCompleteEvent event) -> check("load complete"));
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerStartedEvent event) -> check("server started"));
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> JasioneGuardClient::register);
        LOGGER.info("Jasione snapshot guard enabled");
    }

    /** Jasione 通过反射把自己放进 ModLauncher 的 launch plugin 表，名字固定为 "jasione"。 */
    private static boolean jasionePresent() {
        try {
            return Launcher.INSTANCE != null && Launcher.INSTANCE.environment().findLaunchPlugin("jasione").isPresent();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean initUnsafe() {
        try {
            Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
            Field field = unsafeClass.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            unsafe = field.get(null);
            try {
                shouldBeInitialized = unsafeClass.getMethod("shouldBeInitialized", Class.class);
            } catch (NoSuchMethodException removedInJava22) {
                staticFieldBase = unsafeClass.getMethod("staticFieldBase", Field.class);
                staticFieldOffset = unsafeClass.getMethod("staticFieldOffset", Field.class);
                getObject = unsafeClass.getMethod("getObject", Object.class, long.class);
                LOGGER.info("Jasione snapshot guard: Unsafe.shouldBeInitialized is gone on this Java; reading VALUES without initializing instead");
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Jasione snapshot guard disabled: this JVM cannot tell whether a class is initialized ({})", e.toString());
            return false;
        }
    }

    /** 每个阶段都重新探测，新的缓存类会随游戏运行陆续出现。 */
    public static synchronized void check(String phase) {
        long start = System.nanoTime();
        ClassLoader loader = JasioneSnapshotGuard.class.getClassLoader();
        int filled = 0;
        int findings = 0;
        for (String name : candidates()) {
            Class<?> cache;
            try {
                cache = Class.forName(CACHE_PREFIX + name, false, loader);
            } catch (ClassNotFoundException | LinkageError e) {
                continue;
            }
            try {
                if (!isInitialized(cache)) {
                    continue;
                }
                filled++;
                if (!cache.getField("IS_ENUM").getBoolean(null)) {
                    continue;
                }
                Object[] cached = (Object[]) cache.getField("VALUES").get(null);
                Object[] real = Class.forName(name, false, loader).getEnumConstants();
                String diff = diff(cached, real);
                if (diff != null && REPORTED.add(name + ' ' + diff)) {
                    findings++;
                    LOGGER.warn("[{}] Jasione cache of {} no longer matches the enum: {}", phase, name, diff);
                    PENDING_CHAT.add(name.substring(name.lastIndexOf('.') + 1));
                }
            } catch (Throwable t) {
                LOGGER.debug("Could not check Jasione cache of {}", name, t);
            }
        }
        LOGGER.info("[{}] checked {} filled Jasione caches out of {} enums, {} new mismatch(es), {} ms",
            phase, filled, candidates().size(), findings, (System.nanoTime() - start) / 1_000_000L);
    }

    /** 不触发 {@code cache} 的类初始化。 */
    private static boolean isInitialized(Class<?> cache) throws ReflectiveOperationException {
        if (shouldBeInitialized != null) {
            return !(Boolean) shouldBeInitialized.invoke(unsafe, cache);
        }
        // Jasione 的 <clinit> 第一步就给 VALUES 赋值；未初始化时静态字段保持默认值 null。
        Field values = cache.getField("VALUES");
        Object base = staticFieldBase.invoke(unsafe, values);
        long offset = (Long) staticFieldOffset.invoke(unsafe, values);
        return getObject.invoke(unsafe, base, offset) != null;
    }

    /** 取出尚未在聊天栏提示过的枚举名，最多列出几个。返回 null 表示没有新问题。 */
    public static String[] takePendingForChat() {
        synchronized (PENDING_CHAT) {
            if (PENDING_CHAT.isEmpty()) {
                return null;
            }
            int count = PENDING_CHAT.size();
            List<String> shown = PENDING_CHAT.subList(0, Math.min(count, CHAT_NAME_LIMIT));
            String names = String.join(", ", shown) + (count > CHAT_NAME_LIMIT ? ", ..." : "");
            PENDING_CHAT.clear();
            return new String[]{Integer.toString(count), names};
        }
    }

    private static List<String> candidates() {
        List<String> list = candidates;
        if (list == null) {
            list = new ArrayList<>();
            for (ModFileScanData data : ModList.get().getAllScanData()) {
                for (ModFileScanData.ClassData classData : data.getClasses()) {
                    if (classData.parent() != null && "java/lang/Enum".equals(classData.parent().getInternalName())) {
                        list.add(classData.clazz().getClassName());
                    }
                }
            }
            candidates = list;
        }
        return list;
    }

    static String diff(Object[] cached, Object[] real) {
        if (real == null) {
            return null;
        }
        if (cached == null) {
            return "cache is null";
        }
        if (java.util.Arrays.equals(cached, real)) {
            return null;
        }
        Set<Object> inCache = Collections.newSetFromMap(new IdentityHashMap<>());
        Collections.addAll(inCache, cached);
        Set<Object> inReal = Collections.newSetFromMap(new IdentityHashMap<>());
        Collections.addAll(inReal, real);
        List<String> added = new ArrayList<>();
        for (Object constant : real) {
            if (!inCache.contains(constant)) {
                added.add(nameOf(constant));
            }
        }
        List<String> corrupted = new ArrayList<>();
        for (Object constant : cached) {
            if (constant == null || !inReal.contains(constant)) {
                corrupted.add(nameOf(constant));
            }
        }
        StringBuilder out = new StringBuilder();
        if (!added.isEmpty()) {
            out.append("constants added after Jasione cached it (invisible to optimized code): ").append(added);
        }
        if (!corrupted.isEmpty()) {
            if (out.length() > 0) {
                out.append("; ");
            }
            out.append("cached array was overwritten (Jasione analysis bug?): ").append(corrupted);
        }
        if (out.length() == 0) {
            out.append("cached array was reordered (Jasione analysis bug?), cache ")
                .append(names(cached)).append(" vs real ").append(names(real));
        }
        return out.toString();
    }

    private static List<String> names(Object[] values) {
        List<String> out = new ArrayList<>(values.length);
        for (Object value : values) {
            out.add(nameOf(value));
        }
        return out;
    }

    private static String nameOf(Object constant) {
        return constant instanceof Enum<?> e ? e.name() : String.valueOf(constant);
    }
}
