package com.y271727uy.FRMC.capability.hud;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.y271727uy.FRMC.FRMCMod;
import com.y271727uy.FRMC.integration.oculus.OculusIntegration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.GuiOverlayManager;
import net.minecraftforge.client.gui.overlay.NamedGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.Set;

/**
 * HUD 限帧：把 HUD 画进一张离屏图，每秒最多重画 {@code hud_max_fps} 次，其余帧直接贴这张图。
 *
 * <p>混合：HUD 元素颜色通道几乎都用 SRC_ALPHA/1-SRC_ALPHA，画进清成全透明的离屏图时得到预乘透明度的颜色，所以贴回去用
 * ONE/1-SRC_ALPHA。但原版 defaultBlendFunc 的透明度因子是 ONE/ZERO（直接覆盖），半透明或全透明的绘制会把缓存里已有 HUD 的
 * 透明度改低；重画期间由 GlStateManagerHudCaptureBlendMixin 把它换成 ONE/1-SRC_ALPHA（标准叠加），结果才与直接画在画面上一致。
 *
 * <p>会和世界画面做非常规混合的覆盖层（准星反色、暗角、南瓜头、冰冻、传送门、望远镜）不能缓存：重画那一帧把它们从
 * 离屏图里排除（记下其他 mod 有没有取消它们），每帧单独画：暗角等先画、再贴缓存、最后画准星。
 *
 * <p>立即重画：到时间、窗口/界面尺寸变化、快捷栏选中格变化。完全绕过：配置为 0、F3 打开、没有世界、光影包开着。
 * 只在渲染线程使用。
 */
@Mod.EventBusSubscriber(modid = FRMCMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HudFrameLimiter {
    /** 画在缓存下面、每帧单独画的覆盖层（按原版顺序）。 */
    private static final ResourceLocation[] LIVE_UNDER = {
            VanillaGuiOverlay.VIGNETTE.id(), VanillaGuiOverlay.SPYGLASS.id(), VanillaGuiOverlay.HELMET.id(),
            VanillaGuiOverlay.FROSTBITE.id(), VanillaGuiOverlay.PORTAL.id()
    };
    private static final ResourceLocation CROSSHAIR = VanillaGuiOverlay.CROSSHAIR.id();
    private static final Set<ResourceLocation> LIVE = new HashSet<>();

    /** 其他 mod 的同类覆盖层（由各自的兼容代码登记），画在原版那几层之前；这些 mod 都把它们登记在最底层。 */
    private static final java.util.List<ResourceLocation> EXTRA_LIVE_UNDER = new java.util.ArrayList<>();

    static {
        LIVE.addAll(java.util.Arrays.asList(LIVE_UNDER));
        LIVE.add(CROSSHAIR);
    }

    /**
     * 登记一个必须每帧单独画、画在缓存下面的覆盖层：用乘法类混合改写透明度的暗角等，画进透明缓存会把下面的 HUD 抠掉。
     * 在客户端初始化时调用。
     */
    public static synchronized void registerLiveUnderOverlay(ResourceLocation id) {
        if (LIVE.add(id)) {
            EXTRA_LIVE_UNDER.add(id);
        }
    }

    private static RenderTarget target;
    private static boolean capturing;
    /** 上次重画时，这些覆盖层是否本应被画（没被其他 mod 取消）。 */
    private static final Set<ResourceLocation> LIVE_ENABLED = new HashSet<>();
    private static long lastCaptureNanos;
    private static int lastWidth = -1;
    private static int lastHeight = -1;
    private static int lastGuiScale = -1;
    private static int lastSelectedSlot = -1;

    private HudFrameLimiter() {
    }

    /**
     * 代替 {@code gui.render(guiGraphics, partialTick)}。
     *
     * @param original 原调用
     */
    public static void render(GuiGraphics guiGraphics, float partialTick, Runnable original) {
        Minecraft minecraft = Minecraft.getInstance();
        int maxFps = HudFrameLimitConfig.maxFps();
        if (maxFps <= 0 || minecraft.level == null || minecraft.options.renderDebug
                || !(minecraft.gui instanceof ForgeGui gui) || OculusIntegration.isShaderPackInUse()) {
            original.run();
            return;
        }
        Window window = minecraft.getWindow();
        int width = window.getWidth();
        int height = window.getHeight();
        if (width <= 0 || height <= 0) {
            original.run();
            return;
        }
        int selected = minecraft.player == null ? -1 : minecraft.player.getInventory().selected;
        long now = System.nanoTime();
        boolean sizeChanged = target == null || width != lastWidth || height != lastHeight
                || (int) window.getGuiScale() != lastGuiScale;
        boolean due = now - lastCaptureNanos >= 1_000_000_000L / maxFps;
        if (sizeChanged || due || selected != lastSelectedSlot) {
            capture(minecraft, guiGraphics, original, width, height);
            lastCaptureNanos = now;
            lastWidth = width;
            lastHeight = height;
            lastGuiScale = (int) window.getGuiScale();
            lastSelectedSlot = selected;
        }

        int guiWidth = window.getGuiScaledWidth();
        int guiHeight = window.getGuiScaledHeight();
        for (ResourceLocation id : EXTRA_LIVE_UNDER) {
            renderLive(gui, guiGraphics, id, partialTick, guiWidth, guiHeight);
        }
        for (ResourceLocation id : LIVE_UNDER) {
            renderLive(gui, guiGraphics, id, partialTick, guiWidth, guiHeight);
        }
        guiGraphics.flush();
        composite(guiGraphics, guiWidth, guiHeight);
        renderLive(gui, guiGraphics, CROSSHAIR, partialTick, guiWidth, guiHeight);
        guiGraphics.flush();
    }

    private static void capture(Minecraft minecraft, GuiGraphics guiGraphics, Runnable original, int width, int height) {
        guiGraphics.flush();
        if (target == null) {
            target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        } else if (target.width != width || target.height != height) {
            target.resize(width, height, Minecraft.ON_OSX);
        }
        target.setClearColor(0.0f, 0.0f, 0.0f, 0.0f);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        LIVE_ENABLED.clear();
        capturing = true;
        // 若当前已是原版默认混合，重新设一次，让透明度修正（GlStateManagerHudCaptureBlendMixin）立即生效。
        RenderSystem.defaultBlendFunc();
        try {
            original.run();
            guiGraphics.flush();
        } finally {
            capturing = false;
            RenderSystem.defaultBlendFunc();
            minecraft.getMainRenderTarget().bindWrite(true);
        }
    }

    /** 正在重画缓存时返回缓存图，否则 null；供 getMainRenderTarget 重定向使用。 */
    public static RenderTarget captureTarget() {
        return capturing ? target : null;
    }

    /** 重画时把需要每帧单独画的覆盖层排除出离屏图；最低优先级，能看到其他 mod 是否已经取消了它。 */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
        if (!capturing) {
            return;
        }
        ResourceLocation id = event.getOverlay().id();
        if (LIVE.contains(id)) {
            if (!event.isCanceled()) {
                LIVE_ENABLED.add(id);
            }
            event.setCanceled(true);
        }
    }

    private static void renderLive(ForgeGui gui, GuiGraphics guiGraphics, ResourceLocation id, float partialTick,
                                   int guiWidth, int guiHeight) {
        if (!LIVE_ENABLED.contains(id)) {
            return;
        }
        NamedGuiOverlay overlay = GuiOverlayManager.findOverlay(id);
        if (overlay != null) {
            // 正常流程里这些覆盖层前面总有别的元素开启了混合（例如 Dungeons Delight 的暗角依赖前一个覆盖层开的混合），
            // 单独画时没有，先补上默认状态。
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            overlay.overlay().render(gui, guiGraphics, partialTick, guiWidth, guiHeight);
        }
    }

    private static void composite(GuiGraphics guiGraphics, int guiWidth, int guiHeight) {
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        Matrix4f pose = guiGraphics.pose().last().pose();
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // 离屏图原点在左下，界面原点在左上。
        builder.vertex(pose, 0.0f, guiHeight, 0.0f).uv(0.0f, 0.0f).endVertex();
        builder.vertex(pose, guiWidth, guiHeight, 0.0f).uv(1.0f, 0.0f).endVertex();
        builder.vertex(pose, guiWidth, 0.0f, 0.0f).uv(1.0f, 1.0f).endVertex();
        builder.vertex(pose, 0.0f, 0.0f, 0.0f).uv(0.0f, 1.0f).endVertex();
        BufferUploader.drawWithShader(builder.end());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }
}
