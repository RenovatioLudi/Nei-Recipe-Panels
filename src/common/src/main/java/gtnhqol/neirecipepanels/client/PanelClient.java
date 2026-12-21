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
import gtnhqol.neirecipepanels.network.Packets;
import net.minecraft.client.Minecraft;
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

    private PanelClient() {}

    public static void init(boolean neiLoaded, Consumer<Object> packetSender) {
        toServer = packetSender != null ? packetSender : p -> {};
        NeiCompat.init(neiLoaded);

        NEIRecipePanels.client = new NEIRecipePanels.ClientHooks() {
            @Override
            public void openPanelRecipe(CompoundTag snapshot, boolean usage) {
                if (snapshot == null) return;
                if (!NeiCompat.isLoaded()) {
                    chat("neirecipepanels.recipe.unsupported");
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

    public static void onSyncConfig(Packets.SyncConfig packet) {
        PanelConfig.Synced.apply(PanelConfig.PanelMode.fromOrdinal(packet.panelModeOrdinal()),
                packet.consumeInCreative());
    }

    /** Client tick: draws queued panel pictures (1.20.1 and 1.21.1). */
    public static void onClientTick() {
        if (NeiCompat.isLoaded()) PanelTextures.tick();
    }

    public static void onDisconnect() {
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

    /**
     * Press R or U over an imprinted Recipe Panel item in any container screen to open its encoded recipe or result uses.
     */
    public static boolean handleContainerKey(AbstractContainerScreen<?> screen, Slot hoveredSlot, int keyCode) {
        if (hoveredSlot == null || !hoveredSlot.hasItem() || !NeiCompat.isLoaded()) return false;
        if (screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox box && box.isFocused()) return false;
        boolean recipe = keyCode == InputConstants.KEY_R;
        boolean usage = keyCode == InputConstants.KEY_U;
        if (recipe == usage) return false;

        ItemStack stack = hoveredSlot.getItem();
        if (!stack.is(NEIRecipePanels.recipePanelItem)) return false;
        CompoundTag snapshot = RecipePanelItem.getSnapshot(stack);
        if (snapshot == null) return false;

        NeiCompat.openPanelRecipe(snapshot, usage);
        return true;
    }
}
