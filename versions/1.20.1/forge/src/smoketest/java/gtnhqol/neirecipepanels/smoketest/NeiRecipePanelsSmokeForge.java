package gtnhqol.neirecipepanels.smoketest;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Forge entry of NEI Recipe Panels test driver ({@link NeiRecipePanelsSmoke}). */
@Mod("neirecipepanels_smoketest")
public final class NeiRecipePanelsSmokeForge {
    public NeiRecipePanelsSmokeForge() {
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        NeiRecipePanelsSmoke core = new NeiRecipePanelsSmoke();
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) core.tick();
        });
    }
}
