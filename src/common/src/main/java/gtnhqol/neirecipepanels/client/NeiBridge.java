package gtnhqol.neirecipepanels.client;

import java.util.ArrayList;
import java.util.List;

import codechicken.nei.api.API;
import codechicken.nei.api.RecipeButton;
import codechicken.nei.api.RecipeId;
import codechicken.nei.api.RecipeDrawing;
import codechicken.nei.api.RecipeInfo;
import codechicken.nei.api.RecipeSelection;
import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The ONLY class that references {@code codechicken.nei.api.*}. Loaded exclusively through {@code NeiCompat} after
 * verifying that {@code notenoughitems} is present on the client.
 */
public final class NeiBridge {

    private static boolean registered;

    //#if >=26.1.2
    private static final Identifier BUTTON_ICON = NEIRecipePanels.id("textures/gui/imprint_button.png");
    //#else
    private static final ResourceLocation BUTTON_ICON = NEIRecipePanels.id("textures/gui/imprint_button.png");
    //#endif

    private NeiBridge() {}

    public static void init() {
        if (registered) return;
        registered = true;

        API.addRecipeButton(new RecipeButton() {
            @Override
            public boolean shows(RecipeInfo recipe) {
                // a server without the mod could not make the panel
                if (recipe == null || recipe.id() == null || !PanelClient.serverHasMod()) return false;
                Player player = Minecraft.getInstance().player;
                return PanelClient.canImprint(player) || !PanelConfig.Client.buttonRequiresBlueprint;
            }

            @Override
            public ItemStack icon(RecipeInfo recipe) {
                return new ItemStack(NEIRecipePanels.recipeBlueprintItem);
            }

            // GTNH draws the whole 16x16 file at 8x8 (the short constructor does that) in NEI's button label colour (GuiRecipePanelButton.java:56-76).
            @Override
            public RecipeButton.Texture texture(RecipeInfo recipe, boolean hovered) {
                int color = !enabled(recipe) ? 0xFFA0A0A0 : hovered ? 0xFFFFFFA0 : 0xFFE0E0E0;
                return new RecipeButton.Texture(BUTTON_ICON, color);
            }

            @Override
            public boolean enabled(RecipeInfo recipe) {
                return recipe != null && !recipe.outputs().isEmpty() && PanelClient.canImprint(Minecraft.getInstance().player);
            }

            @Override
            public List<Component> tooltip(RecipeInfo recipe) {
                if (recipe == null || recipe.outputs().isEmpty()) {
                    return List.of(Component.translatable("neirecipepanels.button.unsupported"));
                }
                Player player = Minecraft.getInstance().player;
                if (PanelClient.canImprint(player)) {
                    return List.of(Component.translatable("neirecipepanels.button.imprint"));
                }
                return List.of(Component.translatable("neirecipepanels.button.needBlueprint"));
            }

            @Override
            public void onClick(RecipeInfo recipe, int mouseButton) {
                if (mouseButton != 0) return;
                if (!enabled(recipe)) return;
                imprintRecipe(recipe);
            }
        });
    }

    /** Captures the currently displayed ingredient alternatives and sends an imprint request to the server. */
    public static boolean imprintRecipe(RecipeInfo recipe) {
        RecipeSnapshot snapshot = capture(recipe);
        if (snapshot == null) {
            PanelClient.chat("neirecipepanels.recipe.unsupported");
            return false;
        }
        NEIRecipePanels.client.sendMakePanel(snapshot.toTag());
        return true;
    }

    /** Captures a {@link RecipeSnapshot} from NEI's read-only {@link RecipeInfo}. */
    public static RecipeSnapshot capture(RecipeInfo recipe) {
        if (recipe == null || recipe.id() == null || recipe.outputs().isEmpty()) return null;
        // The recipe must still be findable, and the alternatives NEI shows right now are what gets saved.
        if (API.findRecipe(recipe.id()).isEmpty()) return null;
        int[] selection = API.currentSelection(recipe).toArray();

        List<RecipeSnapshot.SlotEntry> inputs = new ArrayList<>();
        List<List<ItemStack>> rawInputs = recipe.inputs();
        List<RecipeInfo.Fact> inFacts = recipe.inputFacts();
        for (int i = 0; i < rawInputs.size(); i++) {
            List<ItemStack> options = rawInputs.get(i);
            if (options == null || options.isEmpty()) continue;
            int chosenIdx = i < selection.length && selection[i] >= 0 && selection[i] < options.size() ? selection[i] : 0;
            ItemStack chosen = options.get(chosenIdx);
            if (chosen == null || chosen.isEmpty()) continue;
            boolean consumed = i < inFacts.size() ? inFacts.get(i).consumed() : true;
            RecipeSnapshot.SlotEntry entry = RecipeSnapshot.fromStack(chosen, consumed, 1.0f, chosenIdx);
            if (entry != null) inputs.add(entry);
        }

        List<RecipeSnapshot.SlotEntry> outputs = new ArrayList<>();
        List<ItemStack> rawOutputs = recipe.outputs();
        List<RecipeInfo.Fact> outFacts = recipe.outputFacts();
        for (int i = 0; i < rawOutputs.size(); i++) {
            ItemStack out = rawOutputs.get(i);
            if (out == null || out.isEmpty()) continue;
            float chance = i < outFacts.size() ? outFacts.get(i).chance() : 1.0f;
            RecipeSnapshot.SlotEntry entry = RecipeSnapshot.fromStack(out, true, chance, 0);
            if (entry != null) outputs.add(entry);
        }
        if (outputs.isEmpty()) return null;

        List<RecipeSnapshot.SlotEntry> catalysts = new ArrayList<>();
        for (ItemStack cat : recipe.catalysts()) {
            RecipeSnapshot.SlotEntry entry = RecipeSnapshot.fromStack(cat, true, 1.0f, 0);
            if (entry != null) catalysts.add(entry);
            if (catalysts.size() >= 4) break;
        }

        String title = recipe.type() == null || recipe.type().isBlank() ? "Recipe" : recipe.type();
        return RecipeSnapshot.create(recipe.id().asString(), title, inputs, outputs, catalysts, selection);
    }

    /** Reopens a panel's imprinted recipe (or result usages when {@code usage} is true) in NEI. */
    public static boolean openPanelRecipe(CompoundTag rawSnapshot, boolean usage) {
        RecipeSnapshot snapshot = RecipeSnapshot.read(rawSnapshot);
        if (snapshot == null) {
            PanelClient.chat("neirecipepanels.recipe.invalid");
            return false;
        }
        RecipeId id = RecipeId.parse(snapshot.recipeId());
        if (id == null) {
            PanelClient.chat("neirecipepanels.recipe.invalid");
            return false;
        }
        // GTNH resolves the recipe first for both keys and says why when it cannot (PanelRecipeOpener.java).
        boolean opened;
        if (usage) {
            ItemStack result = snapshot.firstOutputStack();
            opened = API.findRecipe(id).isPresent() && !result.isEmpty() && API.openUsages(result);
        } else {
            opened = API.openRecipe(id);
        }
        if (opened) {
            PanelClient.clearMissing(snapshot.recipeId());
            return true;
        }
        String status = statusKey(snapshot);
        if (status == null || status.isEmpty()) status = "neirecipepanels.recipe.unsupported";
        if (status.equals("neirecipepanels.recipe.missing")) PanelClient.markMissing(snapshot.recipeId());
        PanelClient.chat(status);
        return false;
    }

    public static ItemStack hoveredStack() {
        return API.getHovered().stack();
    }

    /** NEI has no call for "is typing" yet, so ask its text fields; anything it no longer has counts as no. */
    public static boolean takesKeys(net.minecraft.client.gui.screens.Screen screen) {
        if (API.isWindowOpen()) return true;
        try {
            Object search = neiField("searchBox");
            if (search instanceof net.minecraft.client.gui.components.EditBox box && box.isFocused()) return true;
            for (String name : new String[] {"overlay", "tree"}) {
                Object window = neiWindow(name, screen);
                if (window != null && (boolean) call(window, "searchFocused")) return true;
            }
            return false;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** True when NEI's recipe window (where the mouse is) or crafting tree (all of it) lies over the container. */
    public static boolean coversMouse(net.minecraft.client.gui.screens.Screen screen) {
        try {
            if (neiWindow("tree", screen) != null) return true;
            Object recipes = neiWindow("overlay", screen);
            if (recipes == null) return false;
            Minecraft mc = Minecraft.getInstance();
            //#if >=26.4
            double x = mc.mouseHandler.getScaledXPos(mc.getWindow());
            double y = mc.mouseHandler.getScaledYPos(mc.getWindow());
            //#else
            double x = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
            double y = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
            //#endif
            return (boolean) recipes.getClass().getMethod("contains", double.class, double.class).invoke(recipes, x, y);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static Object neiField(String name) throws ReflectiveOperationException {
        java.lang.reflect.Field field = Class.forName("codechicken.nei.client.NEIClientEvents").getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    /** NEI's window of that name when it belongs to this screen, or null. */
    private static Object neiWindow(String name, net.minecraft.client.gui.screens.Screen screen)
            throws ReflectiveOperationException {
        Object window = neiField(name);
        return window != null && call(window, "screen") == screen ? window : null;
    }

    /** Calls one of a NEI window's no-argument methods; the crafting tree's are not public. */
    private static Object call(Object window, String method) throws ReflectiveOperationException {
        java.lang.reflect.Method m = window.getClass().getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(window);
    }

    private static final java.util.Map<String, RecipeDrawing> DRAWINGS = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, RecipeDrawing> eldest) {
            return size() > 128;
        }
    };

    /** NEI's drawing for a saved recipe; one per recipe and selection, kept so it finds its recipe again after reloads. */
    public static RecipeDrawing drawing(RecipeSnapshot snapshot) {
        String key = snapshot.recipeId() + "#" + java.util.Arrays.toString(snapshot.selection());
        RecipeDrawing d = DRAWINGS.get(key);
        if (d == null) {
            RecipeId id = RecipeId.parse(snapshot.recipeId());
            if (id == null) return null;
            d = API.createRecipeDrawing(id, RecipeSelection.of(snapshot.selection()));
            DRAWINGS.put(key, d);
        }
        return d;
    }

    /** The lang key of NEI's status for this snapshot, or "" when it is READY; null when NEI cannot say. */
    public static String statusKey(RecipeSnapshot snapshot) {
        RecipeDrawing d = drawing(snapshot);
        if (d == null) return null;
        return switch (d.status()) {
            case READY -> "";
            case CHOICES_ADJUSTED -> "neirecipepanels.recipe.choices_adjusted";
            case MISSING -> "neirecipepanels.recipe.missing";
            case AMBIGUOUS -> "neirecipepanels.recipe.ambiguous";
            case LOADING -> "neirecipepanels.recipe.loading";
        };
    }

    public static void clearDrawings() {
        DRAWINGS.clear();
    }

    public static boolean openRecipesFor(ItemStack stack) {
        return API.openRecipes(stack);
    }

    public static List<RecipeInfo> visibleRecipes() {
        return API.getVisibleRecipes();
    }
}
