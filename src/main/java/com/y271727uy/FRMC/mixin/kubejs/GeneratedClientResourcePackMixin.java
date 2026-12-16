package com.y271727uy.FRMC.mixin.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.y271727uy.FRMC.integration.kubejs.LangFileMerge;
import dev.latvian.mods.kubejs.client.GeneratedClientResourcePack;
import dev.latvian.mods.kubejs.generator.AssetJsonGenerator;
import dev.latvian.mods.kubejs.script.data.GeneratedData;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 语言文件合并改走 {@link LangFileMerge}（并行解析、不再逐条经过 Key 表）。Checked against KubeJS 2001.6.5-build.26.
 * <p>
 * 原循环从列举 kubejs/assets 开始；这里让那次列举返回空流（循环什么也不做），记下目录，
 * 同时记下 generate 为脚本条目生成的语言对象，generate 结束时再把文件条目并进去。
 */
@Mixin(value = GeneratedClientResourcePack.class, remap = false)
public abstract class GeneratedClientResourcePackMixin {
    @Unique
    private Path frmc$langAssets;

    @Unique
    private Map<ResourceLocation, JsonObject> frmc$scriptedLang;

    @Redirect(method = "generate", at = @At(value = "INVOKE",
            target = "Ljava/nio/file/Files;list(Ljava/nio/file/Path;)Ljava/util/stream/Stream;", ordinal = 0))
    private Stream<Path> frmc$deferLangFiles(Path assets) throws IOException {
        // 目录不存在等异常照原样抛出，由原方法的 catch 打印
        Stream<Path> probe = Files.list(assets);
        probe.close();
        frmc$langAssets = assets;
        return Stream.empty();
    }

    @Redirect(method = "generate", at = @At(value = "INVOKE",
            target = "Ldev/latvian/mods/kubejs/generator/AssetJsonGenerator;json(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonElement;)V"))
    private void frmc$recordScriptedLang(AssetJsonGenerator generator, ResourceLocation id, JsonElement json) {
        if (json instanceof JsonObject object) {
            if (frmc$scriptedLang == null) {
                frmc$scriptedLang = new HashMap<>();
            }
            frmc$scriptedLang.put(id, object);
        }
        generator.json(id, json);
    }

    @Inject(method = "generate", at = @At("TAIL"))
    private void frmc$mergeLangFiles(Map<ResourceLocation, GeneratedData> map, CallbackInfo ci) {
        Path assets = frmc$langAssets;
        Map<ResourceLocation, JsonObject> scripted = frmc$scriptedLang;
        frmc$langAssets = null;
        frmc$scriptedLang = null;
        if (assets != null) {
            LangFileMerge.merge(assets, map, scripted == null ? Map.of() : scripted);
        }
    }
}
