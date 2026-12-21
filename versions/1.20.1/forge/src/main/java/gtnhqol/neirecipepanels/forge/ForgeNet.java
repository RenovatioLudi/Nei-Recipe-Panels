package gtnhqol.neirecipepanels.forge;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.network.Packets;
import gtnhqol.neirecipepanels.network.PanelServer;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.ICustomPacket;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;
import org.apache.commons.lang3.tuple.Pair;

/** Forge 1.20.1 event channels for MakePanel, ConfigurePanel, and SyncConfig. */
final class ForgeNet {

    private static final String PROTOCOL = "1";
    private static final Map<ResourceLocation, EventNetworkChannel> CHANNELS = new HashMap<>();

    private ForgeNet() {}

    private static EventNetworkChannel channel(ResourceLocation id) {
        return CHANNELS.computeIfAbsent(id, i -> NetworkRegistry.newEventChannel(i, () -> PROTOCOL, v -> true, v -> true));
    }

    static void register() {
        toServer(Packets.MAKE_PANEL, Packets.MakePanel::read,
                (player, p) -> PanelServer.handleMakePanel(player, p.snapshotBytes()));
        toServer(Packets.CONFIGURE_PANEL, Packets.ConfigurePanel::read,
                (player, p) -> PanelServer.handleConfigurePanel(player, p.pos(), p.name(), p.transparent()));
        toClient(Packets.SYNC_CONFIG, Packets.SyncConfig::read, ClientHandlers::onSyncConfig);

        NEIRecipePanels.toPlayer = (player, packet) -> {
            if (packet instanceof Packets.SyncConfig p) {
                sendToPlayer(player, Packets.SYNC_CONFIG, p::write);
            }
        };
    }

    private interface Writer {
        void write(FriendlyByteBuf buf);
    }

    private interface ServerHandler<T> {
        void handle(ServerPlayer player, T packet);
    }

    private static <T> void toServer(ResourceLocation id, Function<FriendlyByteBuf, T> reader, ServerHandler<T> handler) {
        channel(id).addListener((NetworkEvent.ClientCustomPayloadEvent event) -> {
            NetworkEvent.Context ctx = event.getSource().get();
            ctx.setPacketHandled(true);
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            T packet = reader.apply(event.getPayload());
            ctx.enqueueWork(() -> handler.handle(player, packet));
        });
    }

    private static <T> void toClient(ResourceLocation id, Function<FriendlyByteBuf, T> reader, Consumer<T> handler) {
        channel(id).addListener((NetworkEvent.ServerCustomPayloadEvent event) -> {
            NetworkEvent.Context ctx = event.getSource().get();
            ctx.setPacketHandled(true);
            T packet = reader.apply(event.getPayload());
            ctx.enqueueWork(() -> handler.accept(packet));
        });
    }

    private static Packet<?> build(NetworkDirection direction, ResourceLocation id, Writer writer) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        writer.write(buf);
        ICustomPacket<Packet<?>> custom = direction.buildPacket(Pair.of(buf, 0), id);
        return custom.getThis();
    }

    private static void sendToPlayer(ServerPlayer player, ResourceLocation id, Writer writer) {
        if (!channel(id).isRemotePresent(player.connection.connection)) return;
        player.connection.send(build(NetworkDirection.PLAY_TO_CLIENT, id, writer));
    }

    static void sendToServer(Object packet) {
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        if (packet instanceof Packets.MakePanel p) {
            conn.send(build(NetworkDirection.PLAY_TO_SERVER, Packets.MAKE_PANEL, p::write));
        } else if (packet instanceof Packets.ConfigurePanel p) {
            conn.send(build(NetworkDirection.PLAY_TO_SERVER, Packets.CONFIGURE_PANEL, p::write));
        }
    }
}
