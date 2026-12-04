package com.y271727uy.FRMC.integration.stellarview;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.slf4j.Logger;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 把 Stellar View 天体用到的贴图拼成一张图集，供合批绘制使用。
 *
 * <p>贴图在第一次被画到时登记，下一帧结束时连同已有的一起重建图集；重建前这些贴图照常走 Stellar View 原来的
 * 单独绘制。贴图从资源管理器读取，所以资源包覆盖照样生效；读不到的（例如运行时动态注册的贴图）永久走原路径。
 * 每张贴图四周复制 1 像素边缘，最近邻采样在边界上不会取到相邻贴图。资源重载时整张图集作废。
 *
 * <p>只在渲染线程使用。
 */
public final class SkyObjectAtlas {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation ATLAS_ID = new ResourceLocation("frmc", "stellarview_sky_atlas");
    private static final int PADDING = 1;
    private static final int MAX_SIZE = 4096;

    /** 贴图 -> {u0, v0, u1, v1}（图集里的 UV 范围）。 */
    private static final Map<ResourceLocation, float[]> RECTS = new HashMap<>();
    private static final Set<ResourceLocation> UNBATCHABLE = new HashSet<>();
    private static final Set<ResourceLocation> REQUESTED = new LinkedHashSet<>();
    /** 贴图 -> GL 纹理 id，省掉每层一次 TextureManager 查找；资源重载时清空。 */
    private static final Map<ResourceLocation, Integer> TEXTURE_IDS = new HashMap<>();
    private static DynamicTexture texture;

    private SkyObjectAtlas() {
    }

    /** 贴图在图集里的 UV 范围；还不在图集里时登记下来并返回 null。 */
    static float[] rect(ResourceLocation location) {
        float[] rect = RECTS.get(location);
        if (rect == null && !UNBATCHABLE.contains(location)) {
            REQUESTED.add(location);
        }
        return rect;
    }

    /** 与 {@code RenderSystem.setShaderTexture(0, location)} 设置的 id 相同，但结果被缓存。 */
    static int glTextureId(ResourceLocation location) {
        Integer id = TEXTURE_IDS.get(location);
        if (id == null) {
            id = Minecraft.getInstance().getTextureManager().getTexture(location).getId();
            TEXTURE_IDS.put(location, id);
        }
        return id;
    }

    static int textureId() {
        return texture == null ? 0 : texture.getId();
    }

    /** 有新登记的贴图时重建图集。在一帧天空画完之后调用。 */
    static void rebuildIfNeeded() {
        if (REQUESTED.isEmpty()) {
            return;
        }
        Set<ResourceLocation> wanted = new LinkedHashSet<>(RECTS.keySet());
        wanted.addAll(REQUESTED);
        REQUESTED.clear();

        List<Entry> entries = new ArrayList<>();
        for (ResourceLocation location : wanted) {
            NativeImage image = load(location);
            if (image == null) {
                UNBATCHABLE.add(location);
            } else {
                entries.add(new Entry(location, image));
            }
        }
        try {
            pack(entries);
        } finally {
            for (Entry entry : entries) {
                entry.image.close();
            }
        }
    }

    /** 资源重载后贴图可能被资源包替换，整张图集作废，之后按需重建。 */
    public static void invalidate() {
        RECTS.clear();
        UNBATCHABLE.clear();
        REQUESTED.clear();
        TEXTURE_IDS.clear();
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(ATLAS_ID);
            texture = null;
        }
    }

    private static NativeImage load(ResourceLocation location) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream stream = resource.get().open()) {
            return NativeImage.read(NativeImage.Format.RGBA, stream);
        } catch (Exception e) {
            LOGGER.debug("Stellar View sky batching: cannot read {}, drawing it unbatched", location, e);
            return null;
        }
    }

    private static void pack(List<Entry> entries) {
        // 按高度从大到小排，逐行（shelf）摆放。
        entries.sort((a, b) -> Integer.compare(b.image.getHeight(), a.image.getHeight()));
        int widest = 0;
        long area = 0;
        for (Entry entry : entries) {
            widest = Math.max(widest, entry.image.getWidth() + 2 * PADDING);
            area += (long) (entry.image.getWidth() + 2 * PADDING) * (entry.image.getHeight() + 2 * PADDING);
        }
        int width = Math.max(64, nextPowerOfTwo(Math.max(widest, (int) Math.ceil(Math.sqrt(area)))));
        if (width > MAX_SIZE) {
            width = MAX_SIZE;
        }

        int x = 0;
        int y = 0;
        int rowHeight = 0;
        List<Entry> placed = new ArrayList<>();
        for (Entry entry : entries) {
            int w = entry.image.getWidth() + 2 * PADDING;
            int h = entry.image.getHeight() + 2 * PADDING;
            if (w > width) {
                UNBATCHABLE.add(entry.location);
                continue;
            }
            if (x + w > width) {
                x = 0;
                y += rowHeight;
                rowHeight = 0;
            }
            if (y + h > MAX_SIZE) {
                UNBATCHABLE.add(entry.location);
                continue;
            }
            entry.x = x;
            entry.y = y;
            placed.add(entry);
            x += w;
            rowHeight = Math.max(rowHeight, h);
        }
        int height = nextPowerOfTwo(Math.max(1, y + rowHeight));

        NativeImage atlas = new NativeImage(width, height, true);
        atlas.fillRect(0, 0, width, height, 0);
        RECTS.clear();
        for (Entry entry : placed) {
            NativeImage image = entry.image;
            int w = image.getWidth();
            int h = image.getHeight();
            for (int py = -PADDING; py < h + PADDING; py++) {
                int sy = Math.min(Math.max(py, 0), h - 1);
                for (int px = -PADDING; px < w + PADDING; px++) {
                    int sx = Math.min(Math.max(px, 0), w - 1);
                    atlas.setPixelRGBA(entry.x + PADDING + px, entry.y + PADDING + py, image.getPixelRGBA(sx, sy));
                }
            }
            float u0 = (float) (entry.x + PADDING) / width;
            float v0 = (float) (entry.y + PADDING) / height;
            RECTS.put(entry.location, new float[]{u0, v0, u0 + (float) w / width, v0 + (float) h / height});
        }

        if (texture == null) {
            texture = new DynamicTexture(atlas);
            Minecraft.getInstance().getTextureManager().register(ATLAS_ID, texture);
        } else {
            // 尺寸可能变化，换一个新的纹理对象。
            Minecraft.getInstance().getTextureManager().release(ATLAS_ID);
            texture = new DynamicTexture(atlas);
            Minecraft.getInstance().getTextureManager().register(ATLAS_ID, texture);
        }
        LOGGER.info("Stellar View sky batching: atlas {}x{} with {} textures ({} drawn unbatched)",
                width, height, RECTS.size(), UNBATCHABLE.size());
    }

    private static int nextPowerOfTwo(int value) {
        int result = 1;
        while (result < value) {
            result <<= 1;
        }
        return result;
    }

    private static final class Entry {
        final ResourceLocation location;
        final NativeImage image;
        int x;
        int y;

        Entry(ResourceLocation location, NativeImage image) {
            this.location = location;
            this.image = image;
        }
    }
}
