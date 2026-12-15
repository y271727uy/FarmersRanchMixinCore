package com.y271727uy.frmc.forgeturbo.boot;

/**
 * 入口 jar（Boot）与 ForgeTurbo 核心（Core）之间的稳定契约。
 * <p>
 * Boot 被解压到实例目录后基本不再更新，Core 随 FRMC 更新。这里的东西一旦发布就<b>只增不改</b>：
 * <ul>
 *   <li>不改名、不删除已有的 manifest 属性和 context 键，不改变它们的含义和值类型；</li>
 *   <li>入口方法签名固定为 {@code public static void start(Instrumentation, Map<String, Object>)}，
 *       只用 JDK 类型，Boot 和 Core 之间不共享任何自定义类；</li>
 *   <li>需要给 Core 新信息时：新增 context 键，并把 {@link #PROTOCOL} 加一；
 *       Core 读 {@link #KEY_BOOT_PROTOCOL} 判断旧 Boot 没提供哪些键，自行降级；</li>
 *   <li>Core 必须依赖新 Boot 才能工作时：提高 Core manifest 里的 {@link #ATTR_MIN_BOOT_PROTOCOL}，
 *       旧 Boot 会跳过加载并提示更新，而不是崩溃。</li>
 * </ul>
 * Core 侧有一份同值的副本（{@code com.y271727uy.frmc.forgeturbo.BootContract}），两边必须保持一致。
 */
public final class BootContract {
    /**
     * 本 Boot 实现的协议版本。
     * <ul>
     *   <li>1：首版。</li>
     *   <li>2：新增 {@link #KEY_BOOT_MODE}；新增 Agent-Class（动态挂载入口）；
     *       premain 一开始就设置 {@link #PROP_BOOT_PREMAIN}。</li>
     * </ul>
     */
    public static final int PROTOCOL = 2;

    // ---- Core jar 的 manifest 属性 ----
    /** Core 入口类的全限定名。 */
    public static final String ATTR_CORE_ENTRY = "ForgeTurbo-Core-Entry";
    /** Core 运行所需的最低 Boot 协议版本（整数）。 */
    public static final String ATTR_MIN_BOOT_PROTOCOL = "ForgeTurbo-Min-Boot-Protocol";

    /** Core 入口方法名。 */
    public static final String ENTRY_METHOD = "start";

    // ---- 传给 Core 的 context 键（值类型写在注释里）----
    /** Integer：Boot 协议版本。 */
    public static final String KEY_BOOT_PROTOCOL = "boot.protocol";
    /** String：Boot 的 Implementation-Version，开发环境为 "dev"。 */
    public static final String KEY_BOOT_VERSION = "boot.version";
    /** java.nio.file.Path：Boot jar 自身路径。 */
    public static final String KEY_BOOT_JAR = "boot.jar";
    /** java.nio.file.Path：实例（游戏）目录。 */
    public static final String KEY_GAME_DIR = "game.dir";
    /** java.nio.file.Path：mods 目录。 */
    public static final String KEY_MODS_DIR = "mods.dir";
    /** java.nio.file.Path：Core 所在的外层 jar（FRMC）。 */
    public static final String KEY_CORE_SOURCE = "core.source";
    /** String：-javaagent 的参数原文，可能为空串。 */
    public static final String KEY_AGENT_ARGS = "agent.args";
    /** java.util.function.Consumer&lt;String&gt;：日志输出（log4j 尚未初始化）。 */
    public static final String KEY_LOG = "log";
    /**
     * String（协议 2 起）：{@link #MODE_PREMAIN} 或 {@link #MODE_ATTACH}。缺省（协议 1）即 premain。
     * attach 模式下 Forge 已经跑到加载语言提供器，更早的阶段（发现 mod 文件等）已经过去。
     */
    public static final String KEY_BOOT_MODE = "boot.mode";
    public static final String MODE_PREMAIN = "premain";
    public static final String MODE_ATTACH = "attach";

    // ---- 系统属性 ----
    /** 设为 true 时整体关闭 ForgeTurbo。 */
    public static final String PROP_DISABLE = "forgeturbo.disable";
    /** Boot 成功启动 Core 后设置，值为 Boot 版本；PLUGIN 层里那份 Core 用它判断 agent 已激活。 */
    public static final String PROP_BOOT_ACTIVE = "forgeturbo.boot.active";
    /**
     * （协议 2 起）premain 一进入就设置，不论之后成功与否：表示玩家手动加了 -javaagent。
     * 有它时绝不自挂（agentmain 直接返回，Core 也不发起自挂），避免同一进程里出现两份核心。
     */
    public static final String PROP_BOOT_PREMAIN = "forgeturbo.boot.premain";

    private BootContract() {
    }
}
