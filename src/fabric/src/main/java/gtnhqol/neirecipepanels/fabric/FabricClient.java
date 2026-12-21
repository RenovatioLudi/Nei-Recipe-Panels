package gtnhqol.neirecipepanels.fabric;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.client.PanelClient;
import gtnhqol.neirecipepanels.client.RecipePanelBlockEntityRenderer;
import gtnhqol.neirecipepanels.network.Packets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//#if 1.20.1
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
//#else
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//#endif
import net.fabricmc.loader.api.FabricLoader;
//#if <26.4
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
//#else
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.Registry;
//#endif

/** Fabric client entry point (1.20.1 - 26.4). */
public final class FabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        //#if <26.4
        BlockEntityRenderers.register(NEIRecipePanels.recipePanelBlockEntity, RecipePanelBlockEntityRenderer::new);
        //#else
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, NEIRecipePanels.id("recipe_panel"),
                RecipePanelBlockEntityRenderer.provider());
        //#endif

        //#if >=1.21.1
        ClientPlayNetworking.registerGlobalReceiver(Packets.SyncConfig.TYPE,
                (payload, ctx) -> PanelClient.onSyncConfig(payload));
        //#else
        ClientPlayNetworking.registerGlobalReceiver(Packets.SYNC_CONFIG, (client, handler, buf, sender) -> {
            Packets.SyncConfig packet = Packets.SyncConfig.read(buf);
            client.execute(() -> PanelClient.onSyncConfig(packet));
        });
        //#endif

        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> PanelClient.onClientTick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PanelClient.onDisconnect());

        PanelClient.init(
                FabricLoader.getInstance().isModLoaded("notenoughitems"),
                packet -> {
                    //#if >=1.21.1
                    if (packet instanceof CustomPacketPayload payload && ClientPlayNetworking.canSend(payload.type())) {
                        ClientPlayNetworking.send(payload);
                    }
                    //#else
                    if (packet instanceof Packets.MakePanel p && ClientPlayNetworking.canSend(Packets.MAKE_PANEL)) {
                        FriendlyByteBuf buf = PacketByteBufs.create();
                        p.write(buf);
                        ClientPlayNetworking.send(Packets.MAKE_PANEL, buf);
                    } else if (packet instanceof Packets.ConfigurePanel p && ClientPlayNetworking.canSend(Packets.CONFIGURE_PANEL)) {
                        FriendlyByteBuf buf = PacketByteBufs.create();
                        p.write(buf);
                        ClientPlayNetworking.send(Packets.CONFIGURE_PANEL, buf);
                    }
                    //#endif
                });
    }
}
