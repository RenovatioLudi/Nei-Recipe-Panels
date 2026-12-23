package gtnhqol.neirecipepanels.neoforge;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.client.PanelClient;
import gtnhqol.neirecipepanels.client.RecipePanelBlockEntityRenderer;
import gtnhqol.neirecipepanels.network.Packets;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
//#if <26.4
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
//#else
import net.minecraft.client.core.registries.ClientRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
//#endif
//#if >=26.1.2
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
//#else
import net.neoforged.neoforge.network.PacketDistributor;
//#endif
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge client entry point (1.21.1 - 26.4). */
@Mod(value = NEIRecipePanels.MODID, dist = Dist.CLIENT)
public final class NeoForgeClient {

    public NeoForgeClient(IEventBus modBus) {
        modBus.addListener(NeoForgeClient::onClientSetup);
        modBus.addListener(NeoForgeClient::registerRenderers);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> PanelClient.onClientTick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> PanelClient.onDisconnect());
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PanelClient.init(
                ModList.get().isLoaded("notenoughitems"),
                packet -> {
                    // a server without the mod has no channel for it
                    var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
                    if (packet instanceof CustomPacketPayload payload && connection != null && connection.hasChannel(payload.type())) {
                        //#if >=26.1.2
                        ClientPacketDistributor.sendToServer(payload);
                        //#else
                        PacketDistributor.sendToServer(payload);
                        //#endif
                    }
                }));
    }

    //#if <26.4
    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(NEIRecipePanels.recipePanelBlockEntity, RecipePanelBlockEntityRenderer::new);
    }
    //#else
    // 26.4 moved block entity renderers into a client registry keyed by the block entity type's id.
    private static void registerRenderers(RegisterEvent event) {
        event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, helper ->
                helper.register(NEIRecipePanels.id("recipe_panel"), RecipePanelBlockEntityRenderer.provider()));
    }
    //#endif

    static void onSyncConfig(Packets.SyncConfig payload) {
        PanelClient.onSyncConfig(payload);
    }
}
