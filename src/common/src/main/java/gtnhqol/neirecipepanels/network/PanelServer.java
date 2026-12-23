package gtnhqol.neirecipepanels.network;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.config.PanelSettings;
import gtnhqol.neirecipepanels.item.RecipePanelItem;
import gtnhqol.neirecipepanels.recipe.BoundedNbt;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Server-side handlers for imprinting, configuring panels, and syncing config on join. */
public final class PanelServer {

    private static final double MAX_CONFIG_DISTANCE_SQ = 64.0;

    private PanelServer() {}

    public static void onPlayerJoin(ServerPlayer player) {
        if (player == null) return;
        NEIRecipePanels.toPlayer.accept(player, Packets.SyncConfig.current());
    }

    public static void handleMakePanel(ServerPlayer player, byte[] snapshotBytes) {
        if (player == null || !player.isAlive()) return;

        int maxBytes = Math.min(PanelConfig.Server.maxSnapshotBytes, BoundedNbt.MAX_BYTES);
        CompoundTag raw = BoundedNbt.decode(snapshotBytes, maxBytes);
        CompoundTag sanitized = RecipeSnapshot.sanitize(raw, PanelConfig.Server.maxIngredients, maxBytes);
        if (sanitized == null) {
            player.sendSystemMessage(Component.translatable("neirecipepanels.chat.badSnapshot"));
            return;
        }

        PanelConfig.PanelMode mode = PanelConfig.Server.panelMode;
        if (mode == PanelConfig.PanelMode.DISABLED) {
            player.sendSystemMessage(Component.translatable("neirecipepanels.chat.notAllowed"));
            return;
        }
        boolean creative = player.isCreative();
        if (mode == PanelConfig.PanelMode.CREATIVE_ONLY && !creative) {
            player.sendSystemMessage(Component.translatable("neirecipepanels.chat.notAllowed"));
            return;
        }
        if (mode == PanelConfig.PanelMode.OP_ONLY && !isOp(player)) {
            player.sendSystemMessage(Component.translatable("neirecipepanels.chat.notAllowed"));
            return;
        }

        boolean spend = !creative || PanelConfig.Server.consumeInCreative;
        if (spend && !consumeBlueprint(player)) {
            player.sendSystemMessage(Component.translatable("neirecipepanels.chat.needBlueprint"));
            return;
        }

        ItemStack panel = RecipePanelItem.withSnapshot(sanitized);
        if (!player.getInventory().add(panel)) {
            //#if >=26.3
            player.drop(panel, false, net.minecraft.util.Prediction.SERVER_ONLY);
            //#else
            player.drop(panel, false);
            //#endif
        }
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) {
            player.containerMenu.broadcastChanges();
        }
    }

    public static void handleConfigurePanel(ServerPlayer player, BlockPos pos, String name, boolean transparent) {
        if (player == null || !player.isAlive() || pos == null) return;
        Level level = player.level();
        if (level.isClientSide() || !level.isInWorldBounds(pos) || !level.isLoaded(pos)) return;
        double distSq = player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (!(distSq <= MAX_CONFIG_DISTANCE_SQ)) return;
        if (!level.getBlockState(pos).is(NEIRecipePanels.recipePanelBlock)) return;
        if (!level.mayInteract(player, pos)) return;
        // GTNH canPlayerEdit (ConfigurePanelMessage.java:123): adventure mode may not rename a panel
        if (!player.mayUseItemAt(pos, level.getBlockState(pos).getValue(RecipePanelBlock.FACING), player.getMainHandItem())) return;

        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof RecipePanelBlockEntity panel)) return;

        PanelSettings settings = new PanelSettings();
        settings.customName = PanelSettings.trim(name == null ? "" : name.trim());
        settings.transparent = transparent;
        panel.setSettings(settings.isEmpty() ? null : settings.toTag());
    }

    private static boolean consumeBlueprint(ServerPlayer player) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(NEIRecipePanels.recipeBlueprintItem)) {
                stack.shrink(1);
                if (stack.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
                inv.setChanged();
                return true;
            }
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (!carried.isEmpty() && carried.is(NEIRecipePanels.recipeBlueprintItem)) {
            carried.shrink(1);
            if (carried.isEmpty()) player.containerMenu.setCarried(ItemStack.EMPTY);
            return true;
        }
        return false;
    }

    private static boolean isOp(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return false;
        //#if >=26.1.2
        return server.getPlayerList().isOp(player.nameAndId());
        //#else
        return server.getPlayerList().isOp(player.getGameProfile());
        //#endif
    }
}
