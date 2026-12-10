package com.y271727uy.FRMC.integration.travelerstitles;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server → client: the structures the player currently stands in, most specific (smallest) first.
 * Sent only when that list changes. Common side; holds no Traveler's Titles references.
 */
public final class StructureTitleNetwork {
    private static final String PROTOCOL = "1";
    static final int MAX_ENTRIES = 8;
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("frmc", "travelers_titles"),
            () -> PROTOCOL,
            NetworkRegistry.acceptMissingOr(PROTOCOL),
            NetworkRegistry.acceptMissingOr(PROTOCOL));

    private StructureTitleNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, StructuresPacket.class,
                StructuresPacket::encode, StructuresPacket::decode, StructuresPacket::handle);
    }

    static boolean canSend(ServerPlayer player) {
        return player.connection != null && CHANNEL.isRemotePresent(player.connection.connection);
    }

    static void send(ServerPlayer player, List<Entry> entries) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new StructuresPacket(entries));
    }

    /** One structure instance: its registry id and the chunk its start lives in. */
    public record Entry(ResourceLocation id, long startChunk) {
    }

    public record StructuresPacket(List<Entry> entries) {
        private static void encode(StructuresPacket packet, FriendlyByteBuf buf) {
            int count = Math.min(packet.entries.size(), MAX_ENTRIES);
            buf.writeVarInt(count);
            for (int i = 0; i < count; i++) {
                Entry entry = packet.entries.get(i);
                buf.writeResourceLocation(entry.id());
                buf.writeLong(entry.startChunk());
            }
        }

        private static StructuresPacket decode(FriendlyByteBuf buf) {
            int count = Math.min(buf.readVarInt(), MAX_ENTRIES);
            List<Entry> entries = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                entries.add(new Entry(buf.readResourceLocation(), buf.readLong()));
            }
            return new StructuresPacket(entries);
        }

        private static void handle(StructuresPacket packet, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    com.y271727uy.FRMC.integration.travelerstitles.client.StructureTitleClientGate.accept(packet.entries)));
            context.setPacketHandled(true);
        }
    }
}
