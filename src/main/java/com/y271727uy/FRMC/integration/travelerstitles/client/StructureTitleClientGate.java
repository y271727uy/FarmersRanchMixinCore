package com.y271727uy.FRMC.integration.travelerstitles.client;

import com.y271727uy.FRMC.integration.travelerstitles.StructureTitleNetwork;
import net.minecraftforge.fml.ModList;

import java.util.List;

/**
 * Packet entry point with no Traveler's Titles references, so receiving the packet without the mod
 * installed never loads {@link StructureTitleClient} (which extends a Traveler's Titles class).
 */
public final class StructureTitleClientGate {
    private static final boolean LOADED = ModList.get().isLoaded("travelerstitles");

    private StructureTitleClientGate() {
    }

    public static boolean isAvailable() {
        return LOADED;
    }

    public static void accept(List<StructureTitleNetwork.Entry> entries) {
        if (LOADED) {
            StructureTitleClient.accept(entries);
        }
    }
}
