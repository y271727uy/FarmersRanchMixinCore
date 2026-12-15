package com.y271727uy.FRMC.integration.guideme.scene;

import guideme.scene.GuidebookScene;
import guideme.scene.level.GuidebookLevel;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 每个 GuideME 场景控件上挂一份：分层/材料清单是否启用、当前状态和缓存。
 * 场景编译后不再变化，所以层列表与材料只算一次。
 */
public final class SceneExtrasState {
    private boolean layersEnabled;
    private boolean materialsEnabled;
    private boolean materialsShown;
    @Nullable
    private GuidebookLevel level;
    @Nullable
    private int[] layers;
    private final Map<Integer, List<SceneMaterials.Entry>> materials = new HashMap<>();
    @Nullable
    private LytLayerSlider slider;
    @Nullable
    private LytMaterialsToggle toggle;

    public void bind(@Nullable GuidebookScene scene) {
        level = scene != null ? scene.getLevel() : null;
        layers = null;
        materials.clear();
        materialsShown = false;
        if (level != null) {
            ((SceneLevelLayers) level).frmc$setVisibleLayer(SceneLevelLayers.ALL);
        }
    }

    public void configure(boolean layersEnabled, boolean materialsEnabled) {
        this.layersEnabled = layersEnabled;
        this.materialsEnabled = materialsEnabled;
    }

    @Nullable
    public GuidebookLevel level() {
        return level;
    }

    public int[] layers() {
        if (layers == null) {
            layers = level != null ? SceneMaterials.layers(level) : new int[0];
        }
        return layers;
    }

    public int visibleLayer() {
        return level != null ? ((SceneLevelLayers) level).frmc$getVisibleLayer() : SceneLevelLayers.ALL;
    }

    public void setVisibleLayer(int y) {
        if (level != null) {
            ((SceneLevelLayers) level).frmc$setVisibleLayer(y);
        }
    }

    /** 层号从下往上数，最底层为 1；不在列表里返回 0。 */
    public int layerNumber(int y) {
        int[] ys = layers();
        for (int i = 0; i < ys.length; i++) {
            if (ys[i] == y) {
                return ys.length - i;
            }
        }
        return 0;
    }

    public List<SceneMaterials.Entry> materials() {
        if (level == null) {
            return List.of();
        }
        return materials.computeIfAbsent(visibleLayer(), layer -> SceneMaterials.collect(level, layer));
    }

    public boolean showSlider() {
        return layersEnabled && level != null && layers().length >= 2;
    }

    public boolean showMaterialsToggle() {
        return materialsEnabled && level != null && level.hasFilledBlocks();
    }

    public boolean materialsShown() {
        return materialsShown && showMaterialsToggle();
    }

    public void toggleMaterials() {
        materialsShown = !materialsShown;
    }

    public LytLayerSlider slider() {
        if (slider == null) {
            slider = new LytLayerSlider(this);
        }
        return slider;
    }

    public LytMaterialsToggle toggle() {
        if (toggle == null) {
            toggle = new LytMaterialsToggle(this);
        }
        return toggle;
    }
}
