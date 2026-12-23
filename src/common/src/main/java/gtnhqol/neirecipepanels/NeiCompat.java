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
        loaded = neiModLoaded && hasApi();
        if (neiModLoaded && !loaded) {
            NEIRecipePanels.LOG.warn("NEI Recipe Panels: this NEI is too old for recipe panels' NEI features");
        }
        if (loaded) {
            NeiBridge.init();
            NEIRecipePanels.LOG.info("NEI Recipe Panels: hooked into NEI Rewrite");
        }
    }

    /** NEI Rewrite 1.4.2 as released has neither recipe buttons nor recipe drawings. */
    private static boolean hasApi() {
        try {
            Class.forName("codechicken.nei.api.RecipeButton", false, NeiCompat.class.getClassLoader());
            Class.forName("codechicken.nei.api.RecipeDrawing", false, NeiCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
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
