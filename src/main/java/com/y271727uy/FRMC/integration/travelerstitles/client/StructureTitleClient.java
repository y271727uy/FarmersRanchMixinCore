package com.y271727uy.FRMC.integration.travelerstitles.client;

import com.y271727uy.FRMC.integration.travelerstitles.StructureTitleNetwork;
import com.y271727uy.FRMC.integration.travelerstitles.TravelersTitlesStructureConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Client side of the structure titles. Picks the most specific structure that has a title key and shows it
 * on the level-3 line, below Traveler's Titles' biome/waystone title. Only loaded when Traveler's Titles is.
 */
public final class StructureTitleClient {
    private static final String KEY_PREFIX = "travelerstitles.structure.";

    private static StructureTitleRenderer renderer;
    /** Best titled structure the player is in now, or null. */
    @Nullable
    private static Candidate candidate;
    /** Structure whose title was last handled (shown or skipped as recent); not re-evaluated until it changes. */
    @Nullable
    private static StructureKey handled;
    @Nullable
    private static ClientLevel lastLevel;

    private StructureTitleClient() {
    }

    public record StructureKey(ResourceLocation id, long startChunk) {
    }

    private record Candidate(StructureKey key, Component title, String color) {
    }

    private static StructureTitleRenderer renderer() {
        if (renderer == null) {
            renderer = new StructureTitleRenderer();
        }
        return renderer;
    }

    static void accept(List<StructureTitleNetwork.Entry> entries) {
        candidate = null;
        if (!TravelersTitlesStructureConfig.enabled()) {
            return;
        }
        List<? extends String> blacklist = TravelersTitlesStructureConfig.BLACKLIST.get();
        Language language = Language.getInstance();
        for (StructureTitleNetwork.Entry entry : entries) {
            if (blacklist.contains(entry.id().toString())) {
                continue;
            }
            String key = titleKey(language, entry.id());
            if (key != null) {
                String colorKey = key + ".color";
                String color = language.has(colorKey) ? language.getOrDefault(colorKey) : null;
                candidate = new Candidate(new StructureKey(entry.id(), entry.startChunk()), Component.translatable(key), color);
                return;
            }
        }
    }

    /** Exact key first, then the last path segment (ctov:large/village_plains → ctov.village_plains). */
    @Nullable
    private static String titleKey(Language language, ResourceLocation id) {
        String path = id.getPath();
        String exact = KEY_PREFIX + id.getNamespace() + "." + path.replace('/', '.');
        if (language.has(exact)) {
            return exact;
        }
        int slash = path.lastIndexOf('/');
        if (slash >= 0) {
            String shortKey = KEY_PREFIX + id.getNamespace() + "." + path.substring(slash + 1);
            if (language.has(shortKey)) {
                return shortKey;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != lastLevel) {
            lastLevel = minecraft.level;
            reset();
            return;
        }
        if (renderer == null && candidate == null) {
            return;
        }
        if (minecraft.isPaused()) {
            return;
        }
        StructureTitleRenderer titles = renderer();
        titles.tick();
        Candidate current = candidate;
        if (current == null || current.key().equals(handled) || titles.cooldownTimer > 0) {
            return;
        }
        handled = current.key();
        if (titles.matchesAnyRecentEntry(current.key()::equals)) {
            return;
        }
        titles.applyConfig();
        titles.setColor(current.color() != null ? current.color() : titles.titleDefaultTextColor);
        titles.displayTitle(current.title(), null);
        titles.cooldownTimer = TravelersTitlesStructureConfig.COOLDOWN.get();
        titles.addRecentEntry(current.key());
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Pre event) {
        StructureTitleRenderer titles = renderer;
        if (titles == null || titles.titleTimer <= 0 || Minecraft.getInstance().options.hideGui) {
            return;
        }
        titles.renderText(event.getPartialTick(), event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
        lastLevel = null;
    }

    private static void reset() {
        candidate = null;
        handled = null;
        if (renderer != null) {
            renderer.clearTimer();
            renderer.cooldownTimer = 0;
            renderer.recentEntries.clear();
            renderer.displayedTitle = null;
        }
    }
}
