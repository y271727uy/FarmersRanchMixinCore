package com.y271727uy.FRMC.integration.oculus.flywheel.flywheel;

import com.mojang.blaze3d.shaders.Uniform;
import com.y271727uy.FRMC.integration.oculus.flywheel.iris.GlUniformMcMatrix3f;
import com.y271727uy.FRMC.integration.oculus.flywheel.iris.GlUniformMcMatrix4f;
import dev.engine_room.flywheel.backend.gl.shader.ShaderType;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20;

public class IrisFlwCompatGlProgram extends IrisFlwCompatGlProgramBase {
    public final ShaderInstance shader;
    protected final GlUniformMcMatrix4f uniformIrisProjMat;
    protected final GlUniformMcMatrix4f irisUniformModelViewMat;
    protected final GlUniformMcMatrix3f uniformNormalMatrix;
    protected final GlUniformMcMatrix4f uniformModelViewProjMat;
    private final Matrix4f scratchNormalMat4 = new Matrix4f();
    private final Matrix3f scratchNormalMat3 = new Matrix3f();

    public IrisFlwCompatGlProgram(ShaderInstance shader, ShaderType type, String name) {
        super(shader.getId());
        this.shader = shader;
        int progId = shader.getId();
        if (shader.MODEL_VIEW_MATRIX == null) {
            shader.MODEL_VIEW_MATRIX = new Uniform("ModelViewMat", 10, 16, shader);
            shader.MODEL_VIEW_MATRIX.set(new Matrix4f());
        }

        this.uniformIrisProjMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "iris_ProjMat"));
        this.irisUniformModelViewMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "iris_ModelViewMat"));
        this.uniformNormalMatrix = new GlUniformMcMatrix3f(GL20.glGetUniformLocation(progId, "iris_NormalMat"));
        this.uniformModelViewProjMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "flw_ModelViewProjMat"));
    }

    @Override
    public void bind() {
        this.shader.apply();
        if (RenderLayerEventStateManager.isRenderingShadow()) {
            this.setProjectionMatrix(ShadowRenderer.PROJECTION);
            this.setModelViewMatrix(ShadowRenderer.MODELVIEW);
        } else {
            this.setProjectionMatrix(CapturedRenderingState.INSTANCE.getGbufferProjection());
            this.setModelViewMatrix(CapturedRenderingState.INSTANCE.getGbufferModelView());
        }
    }

    @Override
    public void clear() {
        this.shader.clear();
    }

    public int getProgramHandle() {
        return this.shader.getId();
    }

    @Override
    public void setProjectionMatrix(Matrix4f projectionMatrix) {
        this.uniformIrisProjMat.set(projectionMatrix);
    }

    @Override
    public void setModelViewMatrix(Matrix4f modelView) {
        this.irisUniformModelViewMat.set(modelView);
        if (this.uniformNormalMatrix != null && this.uniformNormalMatrix.isValid()) {
            this.scratchNormalMat4.set(modelView).invert().transpose();
            this.scratchNormalMat3.set(this.scratchNormalMat4);
            this.uniformNormalMatrix.set(this.scratchNormalMat3);
        }
    }
}
