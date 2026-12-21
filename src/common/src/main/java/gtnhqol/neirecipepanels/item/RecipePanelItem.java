package gtnhqol.neirecipepanels.item;

import java.util.List;
import java.util.function.Consumer;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.NbtUtil;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
//#if >=1.21.1
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
//#endif
//#if >=26.1.2
import net.minecraft.world.item.component.TooltipDisplay;
//#endif
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** An imprinted (or blank) Recipe Panel item that can be hung on any solid block face. */
public class RecipePanelItem extends Item {

    public static final String TAG_SNAPSHOT = "snapshot";
    public static final String TAG_SETTINGS = "cfg";

    public RecipePanelItem(Properties properties) {
        super(properties);
    }

    public static ItemStack withSnapshot(CompoundTag snapshot) {
        return withData(snapshot, null);
    }

    public static ItemStack withData(CompoundTag snapshot, CompoundTag settings) {
        ItemStack stack = new ItemStack(NEIRecipePanels.recipePanelItem);
        CompoundTag tag = new CompoundTag();
        if (snapshot != null) {
            tag.put(TAG_SNAPSHOT, snapshot.copy());
        }
        if (settings != null && !settings.isEmpty()) {
            tag.put(TAG_SETTINGS, settings.copy());
        }
        if (!tag.isEmpty()) {
            //#if >=1.21.1
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            //#else
            stack.setTag(tag);
            //#endif
        }
        return stack;
    }

    public static CompoundTag getSnapshot(ItemStack stack) {
        return getCompound(stack, TAG_SNAPSHOT);
    }

    public static CompoundTag getSettings(ItemStack stack) {
        return getCompound(stack, TAG_SETTINGS);
    }

    public static ItemStack getResult(ItemStack stack) {
        CompoundTag raw = getSnapshot(stack);
        if (raw == null) return ItemStack.EMPTY;
        RecipeSnapshot parsed = RecipeSnapshot.read(raw);
        return parsed == null ? ItemStack.EMPTY : parsed.firstOutputStack();
    }

    private static CompoundTag getRootTag(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        //#if >=1.21.1
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : data.copyTag();
        //#else
        return stack.getTag();
        //#endif
    }

    private static CompoundTag getCompound(ItemStack stack, String key) {
        CompoundTag root = getRootTag(stack);
        if (root == null) return null;
        CompoundTag child = NbtUtil.getCompound(root, key);
        return child == null ? null : child.copy();
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        CompoundTag snapshot = getSnapshot(stack);
        if (snapshot == null || stack.isEmpty()) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockPos clickedPos = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockPos placePos = clickedPos.relative(face);

        if (!level.isInWorldBounds(clickedPos) || !level.isInWorldBounds(placePos)) {
            return InteractionResult.PASS;
        }
        if (player != null && (!player.mayUseItemAt(placePos, face, stack) || !level.mayInteract(player, placePos))) {
            return InteractionResult.PASS;
        }
        if (!level.getBlockState(clickedPos).isFaceSturdy(level, clickedPos, face)) {
            return InteractionResult.PASS;
        }
        BlockPlaceContext placeCtx = new BlockPlaceContext(context);
        if (!level.getBlockState(placePos).canBeReplaced(placeCtx)) {
            return InteractionResult.PASS;
        }

        BlockState panelState = NEIRecipePanels.recipePanelBlock.defaultBlockState()
                .setValue(RecipePanelBlock.FACING, face);
        if (!panelState.canSurvive(level, placePos)) {
            return InteractionResult.PASS;
        }

        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        if (!level.setBlock(placePos, panelState, Block.UPDATE_ALL)) {
            return InteractionResult.FAIL;
        }
        BlockEntity be = level.getBlockEntity(placePos);
        if (be instanceof RecipePanelBlockEntity panel) {
            panel.setData(snapshot, getSettings(stack));
        }

        // SoundType.WOOD has volume 1.0 and pitch 1.0 (GTNH: Block.soundTypeWood place sound at (volume + 1) / 2, pitch * 0.8).
        //#if <26.4
        level.playSound(null, placePos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0f, 0.8f);
        //#else
        net.minecraft.world.level.block.sounds.BlockSoundSet sounds = panelState.getSounds(level);
        sounds.placeSound().ifPresent(sound -> level.playSound(null, placePos.getX() + 0.5, placePos.getY() + 0.5,
                placePos.getZ() + 0.5, sound, SoundSource.BLOCKS, (sounds.volume() + 1.0f) / 2.0f, sounds.pitch() * 0.8f));
        //#endif

        if (player == null || !player.isCreative()) {
            stack.shrink(1);
        }
        //#if >=26.1.2
        return InteractionResult.SUCCESS_SERVER;
        //#else
        return InteractionResult.CONSUME;
        //#endif
    }

    private static void addLines(ItemStack stack, Consumer<Component> out) {
        CompoundTag raw = getSnapshot(stack);
        if (raw == null) {
            out.accept(Component.translatable("tooltip.neirecipepanels.panel.blank").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        RecipeSnapshot parsed = RecipeSnapshot.read(raw);
        if (parsed == null) {
            out.accept(Component.translatable("neirecipepanels.recipe.invalid").withStyle(ChatFormatting.GOLD));
            return;
        }
        ItemStack result = parsed.firstOutputStack();
        if (!result.isEmpty()) {
            out.accept(Component.translatable("tooltip.neirecipepanels.panel.recipe", result.getHoverName())
                    .withStyle(ChatFormatting.GRAY));
        }
        out.accept(Component.translatable("tooltip.neirecipepanels.panel.hang").withStyle(ChatFormatting.DARK_GRAY));
        if (NEIRecipePanels.client.isMissing(parsed.recipeId())) {
            out.accept(Component.translatable("neirecipepanels.recipe.missing").withStyle(ChatFormatting.GOLD));
        }
    }

    //#if >=26.1.2
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> out, TooltipFlag flag) {
        addLines(stack, out);
    }
    //#elif >=1.21.1
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        addLines(stack, tooltip::add);
    }
    //#else
    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        addLines(stack, tooltip::add);
    }
    //#endif
}
