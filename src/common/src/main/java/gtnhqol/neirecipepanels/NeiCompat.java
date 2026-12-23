package gtnhqol.neirecipepanels;

import gtnhqol.neirecipepanels.client.NeiBridge;
import net.minecraft.nbt.CompoundTag;

/**
 * Guarded entry point to optional NEI Rewrite integration. Safe to load on dedicated servers or without NEI installed.
 */
public final class NeiCompat {

    private static boolean loaded;
    private static boolean tooOld;

    private NeiCompat() {}

    public static void init(boolean neiModLoaded) {
        loaded = neiModLoaded && hasApi();
        tooOld = neiModLoaded && !loaded;
        if (tooOld) {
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
            Class.forName("codechicken.nei.api.RecipeButton$Texture", false, NeiCompat.class.getClassLoader());
            Class.forName("codechicken.nei.api.RecipeDrawing", false, NeiCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /** NEI is installed but lacks what the panels need, so the player is told instead of the features just missing. */
    public static boolean isTooOld() {
        return tooOld;
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static String statusKey(gtnhqol.neirecipepanels.recipe.RecipeSnapshot snapshot) {
        if (!loaded) return "";
        String key = NeiBridge.statusKey(snapshot);
        return key == null ? "" : key;
    }

    /** True while one of NEI's text boxes or windows has the keyboard. */
    public static boolean takesKeys(net.minecraft.client.gui.screens.Screen screen) {
        return loaded && NeiBridge.takesKeys(screen);
    }

    /** True when one of NEI's windows lies over the mouse, so the container's slot there cannot be seen. */
    public static boolean coversMouse(net.minecraft.client.gui.screens.Screen screen) {
        return loaded && NeiBridge.coversMouse(screen);
    }

    /** The stack under the mouse in NEI's own panels and recipe window, or empty. */
    public static net.minecraft.world.item.ItemStack hoveredStack() {
        return loaded ? NeiBridge.hoveredStack() : net.minecraft.world.item.ItemStack.EMPTY;
    }

    public static void clearDrawings() {
        if (loaded) NeiBridge.clearDrawings();
    }

    public static boolean openPanelRecipe(CompoundTag snapshot, boolean usage) {
        return loaded && NeiBridge.openPanelRecipe(snapshot, usage);
    }
}
