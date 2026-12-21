package gtnhqol.neirecipepanels.smoketest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Fabric entry of NEI Recipe Panels test driver ({@link NeiRecipePanelsSmoke}). */
public final class NeiRecipePanelsSmokeFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        NeiRecipePanelsSmoke core = new NeiRecipePanelsSmoke();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> core.tick());
    }
}
