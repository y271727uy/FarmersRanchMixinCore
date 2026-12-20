package com.y271727uy.FRMC.integration.oculus.flywheel.iris;

import java.nio.FloatBuffer;
import me.jellysquid.mods.sodium.client.gl.shader.uniform.GlUniform;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;

public class GlUniformMcMatrix4f extends GlUniform<Matrix4f> {
    public GlUniformMcMatrix4f(int index) {
        super(index);
    }

    public boolean isValid() {
        return this.index >= 0;
    }

    @Override
    public void set(Matrix4f value) {
        if (this.index < 0) {
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buf = stack.callocFloat(16);
            value.get(buf);
            GL30C.glUniformMatrix4fv(this.index, false, buf);
        }
    }
}
