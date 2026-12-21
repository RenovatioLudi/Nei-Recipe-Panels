package gtnhqol.neirecipepanels;

import gtnhqol.neirecipepanels.client.NeiBridge;
import net.minecraft.nbt.CompoundTag;

/**
 * Guarded entry point to optional NEI Rewrite integration. Safe to load on dedicated servers or without NEI installed.
 */
public final class NeiCompat {

    private static boolean loaded;

    private NeiCompat() {}

    public static void init(boolean neiModLoaded) {
        loaded = neiModLoaded;
        if (loaded) {
            NeiBridge.init();
            NEIRecipePanels.LOG.info("NEI Recipe Panels: hooked into NEI Rewrite");
        }
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static String statusKey(gtnhqol.neirecipepanels.recipe.RecipeSnapshot snapshot) {
        if (!loaded) return "";
        String key = NeiBridge.statusKey(snapshot);
        return key == null ? "" : key;
    }

    public static void clearDrawings() {
        if (loaded) NeiBridge.clearDrawings();
    }

    public static boolean openPanelRecipe(CompoundTag snapshot, boolean usage) {
        return loaded && NeiBridge.openPanelRecipe(snapshot, usage);
    }
}
