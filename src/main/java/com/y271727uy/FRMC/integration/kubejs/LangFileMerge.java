package com.y271727uy.FRMC.integration.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.latvian.mods.kubejs.generator.AssetJsonGenerator;
import dev.latvian.mods.kubejs.script.data.GeneratedData;
import dev.latvian.mods.rhino.mod.util.JsonUtils;
import net.minecraft.resources.ResourceLocation;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * KubeJS（2001.6.5）{@code GeneratedClientResourcePack.generate} 把 kubejs/assets/&lt;ns&gt;/lang/*.json 逐条读进一张
 * {@code HashMap<Key, String>}，与脚本/注册产生的语言条目合并，再按 (命名空间, 语言) 逐条插回新的 JsonObject。
 * 整合包把几十万条汉化放在这里时，这一步要在主线程上花 1 秒多。
 * <p>
 * 这里接管其中“文件”那一半，结果按条目与原逻辑相同：
 * <ul>
 *   <li>文件列举的过滤与异常范围照原样（列举出错则放弃其余文件并打印堆栈；单个文件出错只跳过该文件并打印堆栈）；</li>
 *   <li>文件并行解析（同一个 Gson）；</li>
 *   <li>某 (ns, lang) 已有脚本条目：把文件条目逐条覆盖进 KubeJS 已生成、尚未序列化的那个 JsonObject（原逻辑里文件也后写、覆盖）；</li>
 *   <li>没有：值全是字符串时直接用解析出的对象，否则逐条 {@code getAsString} 复制，遇到不能转的值就停在那里并打印堆栈
 *       （原逻辑同样保留之前的条目）；没有任何条目时不生成文件（原逻辑也不会）。</li>
 * </ul>
 */
public final class LangFileMerge {
    private LangFileMerge() {
    }

    private record LangFile(String namespace, String lang, Path path) {
    }

    private record Parsed(LangFile file, JsonObject json, Exception error) {
    }

    /**
     * @param assets    原逻辑列举的目录（KubeJSPaths.ASSETS）
     * @param generated generate() 的输出表
     * @param scripted  generate() 已为脚本条目生成的语言对象（按资源位置）
     */
    public static void merge(Path assets, Map<ResourceLocation, GeneratedData> generated, Map<ResourceLocation, JsonObject> scripted) {
        List<LangFile> files = list(assets);
        List<Parsed> parsed = files.parallelStream().map(LangFileMerge::parse).toList();
        AssetJsonGenerator generator = new AssetJsonGenerator(generated);
        for (Parsed p : parsed) {
            if (p.error != null) {
                p.error.printStackTrace();
                continue;
            }
            ResourceLocation id = new ResourceLocation(p.file.namespace + ":lang/" + p.file.lang);
            JsonObject target = scripted.get(id);
            if (target != null) {
                copyInto(p.json, target);
            } else if (allStrings(p.json)) {
                if (p.json.size() > 0) {
                    generator.json(id, p.json);
                }
            } else {
                JsonObject copy = new JsonObject();
                copyInto(p.json, copy);
                if (copy.size() > 0) {
                    generator.json(id, copy);
                }
            }
        }
    }

    /**
     * 与原循环相同的列举：目录 → lang 子目录（存在且是目录）→ 普通、可读、以 .json 结尾的文件。
     * 各命名空间并行列举（Windows 上每个目录、每次 isReadable 都要开句柄）；
     * 某个命名空间出错时同原逻辑：它之前的照常处理，它和之后的全部放弃，打印一次堆栈。
     */
    private static List<LangFile> list(Path assets) {
        List<Path> namespaces;
        try (Stream<Path> s = Files.list(assets)) {
            namespaces = s.filter(Files::isDirectory).toList();
        } catch (Exception e) {
            e.printStackTrace();
            return List.of();
        }
        List<Object> perNamespace = namespaces.parallelStream().map(LangFileMerge::listNamespace).toList();
        List<LangFile> files = new ArrayList<>();
        for (Object result : perNamespace) {
            if (result instanceof Exception e) {
                e.printStackTrace();
                break;
            }
            @SuppressWarnings("unchecked")
            List<LangFile> some = (List<LangFile>) result;
            files.addAll(some);
        }
        return files;
    }

    /** @return 该命名空间的语言文件列表，或列举时抛出的异常 */
    private static Object listNamespace(Path dir) {
        try {
            String namespace = dir.getFileName().toString();
            Path langDir = dir.resolve("lang");
            if (!Files.exists(langDir) || !Files.isDirectory(langDir)) {
                return List.of();
            }
            List<Path> entries;
            try (Stream<Path> s = Files.list(langDir)) {
                entries = s.filter(Files::isRegularFile).filter(Files::isReadable).toList();
            }
            List<LangFile> files = new ArrayList<>();
            for (Path file : entries) {
                String name = file.getFileName().toString();
                if (name.endsWith(".json")) {
                    files.add(new LangFile(namespace, name.substring(0, name.length() - 5), file));
                }
            }
            return files;
        } catch (Exception e) {
            return e;
        }
    }

    private static Parsed parse(LangFile file) {
        try (BufferedReader reader = Files.newBufferedReader(file.path)) {
            JsonObject json = JsonUtils.GSON.fromJson(reader, JsonObject.class);
            if (json == null) {
                throw new NullPointerException("empty lang file " + file.path);
            }
            return new Parsed(file, json, null);
        } catch (Exception e) {
            return new Parsed(file, null, e);
        }
    }

    private static boolean allStrings(JsonObject json) {
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            if (!(e.getValue() instanceof JsonPrimitive primitive) || !primitive.isString()) {
                return false;
            }
        }
        return true;
    }

    /** 按文件顺序逐条 {@code getAsString}；遇到不能转字符串的值，之前的条目保留，打印堆栈后停止（同原逻辑）。 */
    private static void copyInto(JsonObject source, JsonObject target) {
        try {
            for (Map.Entry<String, JsonElement> e : source.entrySet()) {
                target.addProperty(e.getKey(), e.getValue().getAsString());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
