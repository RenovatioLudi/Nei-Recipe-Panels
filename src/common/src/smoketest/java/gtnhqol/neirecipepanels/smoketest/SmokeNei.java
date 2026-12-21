package gtnhqol.neirecipepanels.smoketest;

import codechicken.nei.api.API;
import codechicken.nei.api.RecipeInfo;
import gtnhqol.neirecipepanels.client.NeiBridge;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Test driver only: the one place of the driver that touches NEI Rewrite's classes. The driver calls it only after
 * checking that notenoughitems is loaded, so a run with JEI never loads this class.
 */
final class SmokeNei {

    private SmokeNei() {
    }

    /** NEI's own entry point for "show recipes for this item". */
    static boolean openRecipes(ItemStack stack) {
        return API.openRecipes(stack);
    }

    /** How many recipes NEI's recipe screen shows right now. */
    static int visibleRecipes() {
        return API.getVisibleRecipes().size();
    }

    /** The first visible recipe as the Panel button would capture it (null when there is none or it cannot be saved). */
    static CompoundTag captureFirst() {
        List<RecipeInfo> recipes = API.getVisibleRecipes();
        if (recipes.isEmpty()) return null;
        RecipeSnapshot snapshot = NeiBridge.capture(recipes.get(0));
        return snapshot == null ? null : snapshot.toTag();
    }
}
