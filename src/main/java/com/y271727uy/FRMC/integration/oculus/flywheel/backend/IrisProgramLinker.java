package com.y271727uy.FRMC.integration.oculus.flywheel.backend;

import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import com.y271727uy.FRMC.integration.oculus.flywheel.accessors.IrisRenderingPipelineAccessor;
import com.y271727uy.FRMC.integration.oculus.flywheel.accessors.ProgramDirectivesAccessor;
import com.y271727uy.FRMC.integration.oculus.flywheel.accessors.ProgramSourceAccessor;
import com.y271727uy.FRMC.integration.oculus.flywheel.flywheel.IrisFlwCompatGlProgram;
import com.y271727uy.FRMC.integration.oculus.flywheel.flywheel.IrisFlwCompatGlProgramBase;
import com.y271727uy.FRMC.integration.oculus.flywheel.flywheel.RenderLayerEventStateManager;
import com.y271727uy.FRMC.integration.oculus.flywheel.transformer.GlslTransformerVertPatcher;
import dev.engine_room.flywheel.backend.compile.ContextShader;
import dev.engine_room.flywheel.backend.compile.core.LinkResult;
import dev.engine_room.flywheel.backend.compile.core.ProgramLinker;
import dev.engine_room.flywheel.backend.gl.shader.GlProgram;
import dev.engine_room.flywheel.backend.gl.shader.GlShader;
import dev.engine_room.flywheel.backend.gl.shader.ShaderType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.blending.AlphaTestFunction;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.gl.shader.StandardMacros;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;
import net.irisshaders.iris.shaderpack.programs.ProgramFallbackResolver;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import net.minecraft.client.renderer.ShaderInstance;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import org.lwjgl.opengl.GL20;

public class IrisProgramLinker extends ProgramLinker {
    private final Map<ProgramSet, ProgramFallbackResolver> resolvers = new HashMap<>();
    private final Iterable<StringPair> environmentDefines;
    private final GlslTransformerVertPatcher vertPatcher;
    public ContextShader contextShader = ContextShader.DEFAULT;
    private static int programCounter;

    public IrisProgramLinker() {
        this.environmentDefines = StandardMacros.createStandardEnvironmentDefines();
        this.vertPatcher = new GlslTransformerVertPatcher();
    }

    @Override
    public GlProgram link(List<GlShader> shaders, Consumer<GlProgram> preLink) {
        LinkResult linkResult = this.linkInternal(shaders, preLink);
        return linkResult != null && !(linkResult instanceof LinkResult.Failure)
            ? linkResult.unwrap()
            : IrisFlwCompatGlProgramBase.Invalid.INSTANCE;
    }

    @Nullable
    private LinkResult linkInternal(List<GlShader> shaders, Consumer<GlProgram> preLink) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        String vertexSource = null;
        String vertexShaderName = null;
        String fragSource = null;
        String fragShaderName = null;

        for (GlShader shader : shaders) {
            if (shader instanceof IntermediateGlShader intermediateGlShader) {
                if (intermediateGlShader.type == ShaderType.VERTEX) {
                    vertexSource = intermediateGlShader.getSource();
                    vertexShaderName = intermediateGlShader.getName();
                } else if (intermediateGlShader.type == ShaderType.FRAGMENT) {
                    fragSource = intermediateGlShader.getSource();
                    fragShaderName = intermediateGlShader.getName();
                }
            }
        }

        if (pipeline instanceof IrisRenderingPipeline newPipeline
            && vertexSource != null
            && vertexShaderName != null
            && fragSource != null
            && fragShaderName != null) {
            return this.getIrisShaderLinkResult(
                (IrisRenderingPipelineAccessor) newPipeline,
                vertexShaderName,
                vertexSource,
                fragShaderName
            );
        }

        int handle = GL20.glCreateProgram();
        GlProgram out = new GlProgram(handle);
        for (GlShader shader : shaders) {
            GL20.glAttachShader(handle, shader.handle());
        }
        preLink.accept(out);
        GL20.glLinkProgram(handle);
        String log = GL20.glGetProgramInfoLog(handle);
        if (linkSuccessful(handle)) {
            return LinkResult.success(out, log);
        } else {
            out.delete();
            return LinkResult.failure(log);
        }
    }

    @Nullable
    private LinkResult getIrisShaderLinkResult(
        IrisRenderingPipelineAccessor newPipeline,
        String vertexName,
        String vertexSource,
        String fragName
    ) {
        ProgramSet programSet = newPipeline.frmc$getProgramSet();
        boolean isShadow = RenderLayerEventStateManager.isRenderingShadow();
        boolean isEmbedded = this.contextShader == ContextShader.EMBEDDED;
        Optional<ProgramSource> sourceReferenceOpt = this.getProgramSourceReference(programSet, isShadow, isEmbedded);
        if (sourceReferenceOpt.isEmpty()) {
            return null;
        }
        ProgramSource sourceRef = sourceReferenceOpt.get();
        String vertexRef = sourceRef.getVertexSource().orElseThrow();
        String fragRef = sourceRef.getFragmentSource().orElseThrow();
        String newVertexSource = this.vertPatcher.patch(
            vertexRef,
            vertexSource,
            isShadow,
            isEmbedded,
            IrisFlwCompat.isUsingExtendedVertexFormat()
        );
        newVertexSource = JcppProcessor.glslPreprocessSource(newVertexSource, this.environmentDefines);
        String shaderName = vertexName + "_" + fragName;
        ProgramSource newProgramSource = this.programSourceOverrideVertexSource(shaderName, programSet, sourceRef, newVertexSource, fragRef);
        ((ProgramDirectivesAccessor) newProgramSource.getDirectives())
            .frmc$setFlwAlphaTestOverride(new AlphaTest(AlphaTestFunction.GREATER, 0.5F));
        return this.createWorldProgramBySource(shaderName, isShadow, newPipeline, newProgramSource);
    }

    private static boolean linkSuccessful(int handle) {
        return GL20.glGetProgrami(handle, GL20.GL_LINK_STATUS) == GL20.GL_TRUE;
    }

    @Nullable
    protected LinkResult createWorldProgramBySource(
        String name,
        boolean isShadow,
        IrisRenderingPipelineAccessor pipeline,
        ProgramSource processedSource
    ) {
        ShaderInstance override;
        try {
            if (isShadow) {
                override = pipeline.frmc$callCreateShadowShader(
                    this.getFlwShaderName(name, true),
                    processedSource,
                    ProgramId.Block,
                    AlphaTest.ALWAYS,
                    IrisVertexFormats.TERRAIN,
                    false,
                    false,
                    false
                );
            } else {
                override = pipeline.frmc$callCreateShader(
                    this.getFlwShaderName(name, false),
                    processedSource,
                    ProgramId.Block,
                    AlphaTest.ALWAYS,
                    IrisVertexFormats.TERRAIN,
                    FogMode.OFF,
                    false,
                    false,
                    false,
                    false
                );
            }
        } catch (Exception e) {
            IrisFlwCompat.LOGGER.error("Failed to compile Iris-Flywheel shader {}", name, e);
            return LinkResult.failure(e.toString());
        }

        return override != null
            ? LinkResult.success(new IrisFlwCompatGlProgram(override, ShaderType.VERTEX, name), "")
            : null;
    }

    private String getFlwShaderName(String shaderName, boolean isShadow) {
        String id = String.valueOf(programCounter++);
        return isShadow
            ? String.format("shadow_flw_%s_%s", shaderName, id)
            : String.format("gbuffers_flw_%s_%s", shaderName, id);
    }

    @Nonnull
    protected ProgramSource programSourceOverrideVertexSource(
        String shaderName,
        ProgramSet programSet,
        ProgramSource source,
        String vertexSource,
        String fragSource
    ) {
        ShaderProperties properties = ((ProgramSourceAccessor) source).frmc$getShaderProperties();
        BlendModeOverride blendModeOverride = ((ProgramSourceAccessor) source).frmc$getBlendModeOverride();
        return new ProgramSource(
            source.getName() + "_" + shaderName,
            vertexSource,
            source.getGeometrySource().orElse(null),
            source.getTessControlSource().orElse(null),
            source.getTessEvalSource().orElse(null),
            fragSource,
            programSet,
            properties,
            blendModeOverride
        );
    }

    protected Optional<ProgramSource> getProgramSourceReference(ProgramSet programSet, boolean isShadow, boolean isEmbedded) {
        ProgramFallbackResolver resolver = this.resolvers.computeIfAbsent(programSet, ProgramFallbackResolver::new);
        if (isShadow) {
            ProgramSource shadow = resolver.resolve(ProgramId.Shadow).orElse(null);
            if (shadow == null) {
                return Optional.empty();
            }
            ShaderProperties properties = ((ProgramSourceAccessor) shadow).frmc$getShaderProperties();
            BlendModeOverride blendModeOverride = ((ProgramSourceAccessor) shadow).frmc$getBlendModeOverride();
            return Optional.of(new ProgramSource(
                "shadow_flw",
                shadow.getVertexSource().orElseThrow(),
                shadow.getGeometrySource().orElse(null),
                null,
                null,
                shadow.getFragmentSource().orElseThrow(),
                programSet,
                properties,
                blendModeOverride
            ));
        }

        ProgramId refProgramId = isEmbedded ? ProgramId.Terrain : ProgramId.Block;
        ProgramSource refProgram = resolver.resolve(refProgramId).orElse(null);
        if (refProgram == null) {
            return Optional.empty();
        }
        ShaderProperties properties = ((ProgramSourceAccessor) refProgram).frmc$getShaderProperties();
        BlendModeOverride blendModeOverride = ((ProgramSourceAccessor) refProgram).frmc$getBlendModeOverride();
        return Optional.of(new ProgramSource(
            "gbuffer_flw",
            refProgram.getVertexSource().orElseThrow(),
            refProgram.getGeometrySource().orElse(null),
            null,
            null,
            refProgram.getFragmentSource().orElseThrow(),
            programSet,
            properties,
            blendModeOverride
        ));
    }
}
