package com.y271727uy.FRMC.capability.teammap;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Client → server: a player's new team map choice. Server → client: the stored choice.
 * Optional on both ends, so FRMC is not required on the other side.
 */
public final class TeamMapNetwork {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("frmc", "team_map"),
            () -> PROTOCOL,
            NetworkRegistry.acceptMissingOr(PROTOCOL),
            NetworkRegistry.acceptMissingOr(PROTOCOL));

    private TeamMapNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, SetPrefsPacket.class, SetPrefsPacket::encode, SetPrefsPacket::decode,
                SetPrefsPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, SyncPrefsPacket.class, SyncPrefsPacket::encode, SyncPrefsPacket::decode,
                SyncPrefsPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static boolean canSend(ServerPlayer player) {
        return player.connection != null && CHANNEL.isRemotePresent(player.connection.connection);
    }

    static void send(ServerPlayer player, TeamMapPrefs prefs) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SyncPrefsPacket(prefs));
    }

    private static void write(TeamMapPrefs prefs, FriendlyByteBuf buf) {
        buf.writeBoolean(prefs.showTeammates());
        buf.writeBoolean(prefs.shareSelf());
    }

    private static TeamMapPrefs read(FriendlyByteBuf buf) {
        return new TeamMapPrefs(buf.readBoolean(), buf.readBoolean());
    }

    public record SetPrefsPacket(TeamMapPrefs prefs) {
        private static void encode(SetPrefsPacket packet, FriendlyByteBuf buf) {
            write(packet.prefs, buf);
        }

        private static SetPrefsPacket decode(FriendlyByteBuf buf) {
            return new SetPrefsPacket(read(buf));
        }

        private static void handle(SetPrefsPacket packet, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer sender = context.getSender();
            if (sender != null) {
                context.enqueueWork(() -> TeamMapService.update(sender, packet.prefs));
            }
            context.setPacketHandled(true);
        }
    }

    public record SyncPrefsPacket(TeamMapPrefs prefs) {
        private static void encode(SyncPrefsPacket packet, FriendlyByteBuf buf) {
            write(packet.prefs, buf);
        }

        private static SyncPrefsPacket decode(FriendlyByteBuf buf) {
            return new SyncPrefsPacket(read(buf));
        }

        private static void handle(SyncPrefsPacket packet, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    com.y271727uy.FRMC.capability.teammap.client.TeamMapClientState.accept(packet.prefs)));
            context.setPacketHandled(true);
        }
    }
}
