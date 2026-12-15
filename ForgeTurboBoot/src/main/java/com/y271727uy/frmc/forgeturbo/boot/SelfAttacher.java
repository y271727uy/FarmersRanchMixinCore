package com.y271727uy.frmc.forgeturbo.boot;

import com.sun.tools.attach.VirtualMachine;

/**
 * 辅助进程入口：把本 jar 作为 agent 挂到指定的游戏进程上。
 * <p>
 * 游戏进程不能直接挂自己（需要 -Djdk.attach.allowAttachSelf=true 启动参数，或者 Unsafe 之类的 hack），
 * 所以由 FRMC 里的 ForgeTurbo 用同一个 java 可执行文件起一个短命的子进程来做。
 * 不依赖 Unsafe / 原生库；在 JDK 21+ 上目标进程会打印一条“动态加载了 agent”的警告，属正常现象。
 * <p>
 * 用法：{@code java -cp ForgeTurboBoot.jar com.y271727uy.frmc.forgeturbo.boot.SelfAttacher <pid> <agentJar> [agentArgs]}
 * <p>
 * 退出码：0 成功；1 参数错误；2 挂载失败（错误信息在 stderr）。
 */
public final class SelfAttacher {
    private SelfAttacher() {
    }

    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println("usage: SelfAttacher <pid> <agentJar> [agentArgs]");
            System.exit(1);
            return;
        }
        String pid = args[0];
        String agentJar = args[1];
        String agentArgs = args.length > 2 ? args[2] : "";
        try {
            VirtualMachine vm = VirtualMachine.attach(pid);
            try {
                vm.loadAgent(agentJar, agentArgs);
            } finally {
                vm.detach();
            }
        } catch (Throwable t) {
            System.err.println("attach to " + pid + " failed: " + t);
            System.exit(2);
            return;
        }
        System.exit(0);
    }
}
