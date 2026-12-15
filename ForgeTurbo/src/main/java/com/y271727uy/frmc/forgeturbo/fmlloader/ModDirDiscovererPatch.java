package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.ForgeTurboCore;
import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

/**
 * 给 {@code net.minecraftforge.fml.loading.ModDirTransformerDiscoverer.visitFile(Path)} 开头加上
 * {@link ModDirServicePrecheck} 钩子。只在 premain 下有意义：这一步在 SERVICE 层建立之前就跑完了。
 * <p>
 * 方法形状不符（Forge 版本变化）时不改，原样放行。
 */
public final class ModDirDiscovererPatch implements ClassFileTransformer {
    static final String TARGET = "net/minecraftforge/fml/loading/ModDirTransformerDiscoverer";
    private static final String METHOD = "visitFile";
    private static final String DESC = "(Ljava/nio/file/Path;)V";

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (!TARGET.equals(className)) {
            return null;
        }
        try {
            byte[] patched = patch(classfileBuffer);
            ForgeTurboCore.log(patched != null
                    ? "patched ModDirTransformerDiscoverer.visitFile"
                    : "ModDirTransformerDiscoverer.visitFile not found (Forge changed?), left untouched");
            return patched;
        } catch (Throwable t) {
            ForgeTurboCore.log("failed to patch ModDirTransformerDiscoverer, left untouched: " + t);
            return null;
        }
    }

    /** @return 改写后的字节；找不到目标方法时返回 null（不改） */
    public static byte[] patch(byte[] original) {
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        boolean[] found = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (!METHOD.equals(name) || !DESC.equals(descriptor) || (access & Opcodes.ACC_STATIC) == 0) {
                    return mv;
                }
                found[0] = true;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        Hooks.emitPredicateGuard(this, ModDirServicePrecheck.HOOK_KEY, 0, new Object[]{"java/nio/file/Path"});
                    }
                };
            }
        }, ClassReader.EXPAND_FRAMES);
        return found[0] ? writer.toByteArray() : null;
    }
}
