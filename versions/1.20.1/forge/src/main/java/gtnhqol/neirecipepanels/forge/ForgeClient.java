package gtnhqol.neirecipepanels.forge;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.client.PanelClient;
import gtnhqol.neirecipepanels.client.RecipePanelBlockEntityRenderer;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Forge 1.20.1 client setup. */
final class ForgeClient {

    private ForgeClient() {}

    static void init(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() ->
                PanelClient.init(ModList.get().isLoaded("notenoughitems"), ForgeNet::sendToServer)));

        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerBlockEntityRenderer(NEIRecipePanels.recipePanelBlockEntity, RecipePanelBlockEntityRenderer::new));

        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ClientTickEvent event) -> {
            if (event.phase == net.minecraftforge.event.TickEvent.Phase.END) PanelClient.onClientTick();
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> PanelClient.onDisconnect());
    }
}
