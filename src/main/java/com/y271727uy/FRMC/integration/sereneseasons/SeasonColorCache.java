package com.y271727uy.FRMC.integration.sereneseasons;

/**
 * Serene Seasons 季节草/叶颜色缓存。
 *
 * <p>{@code SeasonColorUtil.applySeasonal*Colouring(provider, holder, original)} 在当前维度、配置与标签不变时是纯函数，
 * 坐标只通过 {@code original} 影响结果，所以 key 为 (类型, 群系 holder, 季节提供者, original, 维度)。
 * 位置相关的 override 不经过这里。
 *
 * <p>渲染线程、Embeddium 区块构建线程和 Xaero 都会调用，所以使用一张全局直接映射表：槽内是字段全为 final 的不可变
 * {@link Entry}，整体替换引用，无锁；冲突直接覆盖。失效时把整张表换掉。
 *
 * <p>本类不引用任何 Serene Seasons 或客户端类，双端都可安全加载。
 */
public final class SeasonColorCache {
    public static final int GRASS = 0;
    public static final int FOLIAGE = 1;

    private static final int SIZE = 4096;
    private static final int MASK = SIZE - 1;

    /** 调试开关：{@code -Dfrmc.sereneseasons.colorCache=false} 时完全走原逻辑。 */
    private static final boolean ENABLED =
        !"false".equalsIgnoreCase(System.getProperty("frmc.sereneseasons.colorCache"));

    private static volatile Entry[] table = new Entry[SIZE];

    private SeasonColorCache() {
    }

    public static boolean enabled() {
        return ENABLED;
    }

    /** 当前表；调用方在计算前取一次，存入时传回，保证失效期间算出的结果不会写进新表。 */
    public static Entry[] table() {
        return table;
    }

    /** 命中返回条目（读 {@link Entry#result()}），否则 null。 */
    public static Entry find(Entry[] t, int type, Object holder, Object provider, Object dimension, int original) {
        Entry e = t[index(type, holder, provider, original)];
        if (e != null && e.holder == holder && e.provider == provider && e.original == original
                && e.type == type && e.dimension == dimension) {
            return e;
        }
        return null;
    }

    public static void store(Entry[] t, int type, Object holder, Object provider, Object dimension, int original, int result) {
        if (table != t) {
            return;
        }
        t[index(type, holder, provider, original)] = new Entry(type, holder, provider, dimension, original, result);
    }

    /** 维度切换、登出、标签同步、SS 配置重载时调用。同时释放对旧注册表 holder 的引用。 */
    public static void invalidate() {
        table = new Entry[SIZE];
    }

    private static int index(int type, Object holder, Object provider, int original) {
        int h = System.identityHashCode(holder) * 31 + System.identityHashCode(provider);
        h = h * 31 + original;
        h = h * 31 + type;
        h ^= h >>> 16;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return h & MASK;
    }

    public static final class Entry {
        final int type;
        final Object holder;
        final Object provider;
        final Object dimension;
        final int original;
        final int result;

        Entry(int type, Object holder, Object provider, Object dimension, int original, int result) {
            this.type = type;
            this.holder = holder;
            this.provider = provider;
            this.dimension = dimension;
            this.original = original;
            this.result = result;
        }

        public int result() {
            return result;
        }
    }
}
