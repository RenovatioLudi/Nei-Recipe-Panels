package gtnhqol.neirecipepanels.client;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.NeiCompat;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.item.RecipePanelItem;
import gtnhqol.neirecipepanels.mixin.ContainerScreenAccessor;
import gtnhqol.neirecipepanels.network.Packets;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.mojang.blaze3d.platform.InputConstants;

/** Client-side coordination: packet sending, config sync, missing recipe tracking, and inventory R/U shortcuts. */
public final class PanelClient {

    private static final Set<String> MISSING_RECIPES = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static Consumer<Object> toServer = p -> {};

    private static boolean toldTooOld;
    private static boolean serverHasMod;

    private PanelClient() {}

    public static void init(boolean neiLoaded, Consumer<Object> packetSender) {
        toServer = packetSender != null ? packetSender : p -> {};
        //#if >=1.21.1
        gtnhqol.neirecipepanels.recipe.RecipeSnapshot.registries = () -> {
            Level level = Minecraft.getInstance().level;
            return level == null ? null : level.registryAccess();
        };
        //#endif
        NeiCompat.init(neiLoaded);

        NEIRecipePanels.client = new NEIRecipePanels.ClientHooks() {
            @Override
            public void openPanelRecipe(CompoundTag snapshot, boolean usage) {
                if (snapshot == null) return;
                if (!NeiCompat.isLoaded()) {
                    chat(NeiCompat.isTooOld() ? "neirecipepanels.nei.tooOld" : "neirecipepanels.recipe.unsupported");
                    return;
                }
                NeiCompat.openPanelRecipe(snapshot, usage);
            }

            @Override
            public void openPanelConfig(BlockPos pos) {
                Minecraft mc = Minecraft.getInstance();
                Level level = mc.level;
                if (level == null || pos == null) return;
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof RecipePanelBlockEntity panel) {
                    //#if >=26.2
                    mc.gui.setScreen(new RecipePanelConfigScreen(panel));
                    //#else
                    mc.setScreen(new RecipePanelConfigScreen(panel));
                    //#endif
                }
            }

            @Override
            public void sendMakePanel(CompoundTag snapshot) {
                if (snapshot == null) return;
                toServer.accept(Packets.MakePanel.of(snapshot));
            }

            @Override
            public void sendConfigurePanel(BlockPos pos, String name, boolean transparent) {
                if (pos == null) return;
                toServer.accept(new Packets.ConfigurePanel(pos, name, transparent));
            }

            @Override
            public String statusKey(gtnhqol.neirecipepanels.recipe.RecipeSnapshot snapshot) {
                return NeiCompat.isLoaded() ? NeiCompat.statusKey(snapshot) : "";
            }

            @Override
            public boolean isNeiLoaded() {
                return NeiCompat.isLoaded();
            }
        };
    }

    /** True once the server has sent its settings, which only a server with this mod does. */
    public static boolean serverHasMod() {
        return serverHasMod;
    }

    public static void onSyncConfig(Packets.SyncConfig packet) {
        serverHasMod = true;
        PanelConfig.Synced.apply(PanelConfig.PanelMode.fromOrdinal(packet.panelModeOrdinal()),
                packet.consumeInCreative());
        // the server sends this on joining: the first moment there is a chat to write to
        if (NeiCompat.isTooOld() && !toldTooOld) {
            toldTooOld = true;
            chat("neirecipepanels.nei.tooOld");
        }
    }

    /** True while resources reload (the Mojang loading screen is up). */
    static boolean reloading(Minecraft mc) {
        //#if >=26.2
        return mc.gui.overlay() instanceof net.minecraft.client.gui.screens.LoadingOverlay;
        //#else
        return mc.getOverlay() instanceof net.minecraft.client.gui.screens.LoadingOverlay;
        //#endif
    }

    /** Client tick: draws queued panel pictures and watches a recipe window opened from the world. */
    public static void onClientTick() {
        if (!NeiCompat.isLoaded()) return;
        NeiCompat.tick();
        PanelTextures.tick();
    }

    public static void onDisconnect() {
        toldTooOld = false;
        serverHasMod = false;
        if (NeiCompat.isLoaded()) PanelTextures.clear();
        MISSING_RECIPES.clear();
        if (NeiCompat.isLoaded()) NeiCompat.clearDrawings();
        PanelConfig.Synced.reset();
    }

    public static void markMissing(String recipeId) {
        if (recipeId != null && !recipeId.isEmpty()) {
            MISSING_RECIPES.add(recipeId);
        }
    }

    public static void clearMissing(String recipeId) {
        if (recipeId != null) {
            MISSING_RECIPES.remove(recipeId);
        }
    }

    public static void chat(String translationKey) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            //#if >=26.1.2
            mc.player.sendSystemMessage(Component.translatable(translationKey));
            //#else
            mc.player.displayClientMessage(Component.translatable(translationKey), false);
            //#endif
        }
    }

    /** Matches GTNH GuiRecipePanelButton.canImprint. */
    public static boolean canImprint(Player player) {
        if (player == null) return false;
        boolean creative = player.isCreative();
        PanelConfig.PanelMode mode = PanelConfig.Synced.panelMode;
        if (mode == PanelConfig.PanelMode.DISABLED || (mode == PanelConfig.PanelMode.CREATIVE_ONLY && !creative)) {
            return false;
        }
        if (creative && !PanelConfig.Synced.consumeInCreative) {
            return true;
        }
        if (isBlueprint(player.containerMenu.getCarried())) {
            return true;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            if (isBlueprint(inv.getItem(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBlueprint(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(NEIRecipePanels.recipeBlueprintItem);
    }

    /** GTNH PanelFboManager.requestAnimation: within 3 blocks of the panel's centre, with a clear ray to it. */
    static boolean inAnimationRange(RecipePanelBlockEntity be, Vec3 eye) {
        Direction face = be.getBlockState().getValue(RecipePanelBlock.FACING);
        Vec3 centre = Vec3.atCenterOf(be.getBlockPos()).subtract(new Vec3(face.getStepX(), face.getStepY(), face.getStepZ()).scale(0.49));
        Minecraft mc = Minecraft.getInstance();
        if (eye.distanceToSqr(centre) > 3 * 3 || mc.level == null || mc.player == null) return false;
        BlockHitResult hit = mc.level.clip(new ClipContext(eye, centre, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE,
                mc.player));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(be.getBlockPos());
    }

    /** Set by the smoke test, which cannot hold a real key down. */
    public static boolean testShift;
    /** How often a result was drawn in a panel's place; the smoke test reads it. */
    public static int iconSwaps;

    /** The stack a GUI should draw for {@code stack}: GTNH shows an imprinted panel's result while Shift is held. */
    public static ItemStack guiIcon(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(NEIRecipePanels.recipePanelItem)) return stack;
        Minecraft mc = Minecraft.getInstance();
        //#if <=1.21.1
        boolean shown = mc.screen != null && (testShift || net.minecraft.client.gui.screens.Screen.hasShiftDown());
        //#elif <=26.1.2
        boolean shown = mc.screen != null && (testShift || mc.hasShiftDown());
        //#else
        boolean shown = mc.gui.screen() != null && (testShift || mc.hasShiftDown());
        //#endif
        if (!shown) return stack;
        ItemStack result = RecipePanelItem.getResult(stack);
        if (result == null || result.isEmpty()) return stack;
        iconSwaps++;
        return result;
    }

    /** True when the press matches NEI's own binding of that name, or {@code fallback} when NEI registers none. */
    //#if >=26.1.2
    private static boolean isNeiKey(String name, int fallback, net.minecraft.client.input.KeyEvent key) {
        for (net.minecraft.client.KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            if (mapping.getName().equals(name) && !mapping.isUnbound()) return mapping.matches(key);
        }
        return key.key() == fallback;
    }
    //#else
    private static boolean isNeiKey(String name, int fallback, int keyCode, int scanCode) {
        for (net.minecraft.client.KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            if (mapping.getName().equals(name) && !mapping.isUnbound()) return mapping.matches(keyCode, scanCode);
        }
        return keyCode == fallback;
    }
    //#endif

    /**
     * A key pressed while a container screen is open. True when it was NEI's recipe or usage key over an imprinted panel
     * (a slot of the container or a panel shown by NEI), which opens the panel's recipe or its result's uses.
     */
    //#if >=26.1.2
    public static boolean handleScreenKey(net.minecraft.client.input.KeyEvent key) {
    //#else
    public static boolean handleScreenKey(int keyCode, int scanCode) {
    //#endif
        if (!NeiCompat.isLoaded()) return false;
        Minecraft mc = Minecraft.getInstance();
        //#if >=26.2
        Screen screen = mc.gui.screen();
        //#else
        Screen screen = mc.screen;
        //#endif
        if (!(screen instanceof AbstractContainerScreen<?> container)) return false;
        if (screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox box && box.isFocused()) return false;
        //#if >=26.1.2
        boolean recipe = isNeiKey("key.notenoughitems.recipe", InputConstants.KEY_R, key);
        boolean usage = isNeiKey("key.notenoughitems.usage", InputConstants.KEY_U, key);
        //#else
        boolean recipe = isNeiKey("key.notenoughitems.recipe", InputConstants.KEY_R, keyCode, scanCode);
        boolean usage = isNeiKey("key.notenoughitems.usage", InputConstants.KEY_U, keyCode, scanCode);
        //#endif
        if (recipe == usage || NeiCompat.takesKeys()) return false;

        ItemStack stack = NeiCompat.hoveredStack();
        if (stack.isEmpty() && !NeiCompat.coversMouse()) {
            //#if >=26.4
            var widget = ((ContainerScreenAccessor) container).neirecipepanels$hoveredWidget();
            Slot slot = widget == null ? null : widget.slot();
            //#else
            Slot slot = ((ContainerScreenAccessor) container).neirecipepanels$hoveredSlot();
            //#endif
            if (slot != null) stack = slot.getItem();
        }
        if (!stack.is(NEIRecipePanels.recipePanelItem)) return false;
        CompoundTag snapshot = RecipePanelItem.getSnapshot(stack);
        if (snapshot == null) return false;

        NeiCompat.openPanelRecipe(snapshot, usage);
        return true;
    }
}
