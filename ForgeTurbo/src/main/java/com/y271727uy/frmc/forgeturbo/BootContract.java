package com.y271727uy.frmc.forgeturbo;

/**
 * 与入口 jar 的 {@code com.y271727uy.frmc.forgeturbo.boot.BootContract} 同值的副本（两边不共享类）。
 * 规则见那边的说明：只增不改；新增 context 键时 Boot 协议加一，Core 按 {@link #KEY_BOOT_PROTOCOL} 降级。
 */
public final class BootContract {
    /** 本 Core 需要的最低 Boot 协议，写进 manifest 的 ForgeTurbo-Min-Boot-Protocol（见 build.gradle）。 */
    public static final int MIN_BOOT_PROTOCOL = 1;

    public static final String KEY_BOOT_PROTOCOL = "boot.protocol";
    public static final String KEY_BOOT_VERSION = "boot.version";
    public static final String KEY_BOOT_JAR = "boot.jar";
    public static final String KEY_GAME_DIR = "game.dir";
    public static final String KEY_MODS_DIR = "mods.dir";
    public static final String KEY_CORE_SOURCE = "core.source";
    public static final String KEY_AGENT_ARGS = "agent.args";
    public static final String KEY_LOG = "log";
    /** 协议 2 起；缺省视为 premain。 */
    public static final String KEY_BOOT_MODE = "boot.mode";
    public static final String MODE_PREMAIN = "premain";
    public static final String MODE_ATTACH = "attach";

    public static final String PROP_DISABLE = "forgeturbo.disable";
    public static final String PROP_BOOT_ACTIVE = "forgeturbo.boot.active";
    /** 协议 2 起：premain 一进入就设置，表示手动挂了 -javaagent（不论成功与否）。 */
    public static final String PROP_BOOT_PREMAIN = "forgeturbo.boot.premain";
    /** 入口类，用于在启动参数里识别手动挂的入口 jar（不依赖文件名）。 */
    public static final String BOOT_AGENT_CLASS = "com.y271727uy.frmc.forgeturbo.boot.ForgeTurboBoot";
    /** 设为 false 时，没有 -javaagent 也不自动挂载。 */
    public static final String PROP_ATTACH = "forgeturbo.attach";

    /** 入口 jar 里辅助挂载进程的主类。 */
    public static final String SELF_ATTACHER_CLASS = "com.y271727uy.frmc.forgeturbo.boot.SelfAttacher";

    /** 入口 jar 在核心 jar 内的位置，以及解压到实例目录后的文件名。 */
    public static final String EMBEDDED_BOOT_JAR = "META-INF/forgeturbo/ForgeTurboBoot.jar";
    public static final String BOOT_JAR_FILE_NAME = "ForgeTurboBoot.jar";

    private BootContract() {
    }
}
