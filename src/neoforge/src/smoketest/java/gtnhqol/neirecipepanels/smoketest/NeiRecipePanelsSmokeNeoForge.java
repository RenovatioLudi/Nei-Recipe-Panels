package gtnhqol.neirecipepanels.smoketest;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge entry of NEI Recipe Panels test driver ({@link NeiRecipePanelsSmoke}). */
@Mod(value = "neirecipepanels_smoketest", dist = Dist.CLIENT)
public final class NeiRecipePanelsSmokeNeoForge {
    public NeiRecipePanelsSmokeNeoForge() {
        NeiRecipePanelsSmoke core = new NeiRecipePanelsSmoke();
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> core.tick());
    }
}
