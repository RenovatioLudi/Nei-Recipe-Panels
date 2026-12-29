package gtnhqol.neirecipepanels.block;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.item.RecipePanelItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.nbt.CompoundTag;
//#if >=26.1.2
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ScheduledTickAccess;
//#endif
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A hung recipe panel. Invisible block; all visuals are drawn by {@code RecipePanelBlockEntityRenderer}.
 */
public class RecipePanelBlock extends Block implements EntityBlock {

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

    // 1/16 thick against the supporting block face, matching GTNH RecipePanelBlock.setBoundsForFace.
    private static final VoxelShape SHAPE_DOWN  = Block.box(0, 15, 0, 16, 16, 16);
    private static final VoxelShape SHAPE_UP    = Block.box(0, 0, 0, 16, 1, 16);
    private static final VoxelShape SHAPE_NORTH = Block.box(0, 0, 15, 16, 16, 16);
    private static final VoxelShape SHAPE_SOUTH = Block.box(0, 0, 0, 16, 16, 1);
    private static final VoxelShape SHAPE_WEST  = Block.box(15, 0, 0, 16, 16, 16);
    private static final VoxelShape SHAPE_EAST  = Block.box(0, 0, 0, 1, 16, 16);

    public RecipePanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RecipePanelBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case DOWN -> SHAPE_DOWN;
            case UP -> SHAPE_UP;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case WEST -> SHAPE_WEST;
            case EAST -> SHAPE_EAST;
        };
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction face = state.getValue(FACING);
        return holdsPanel(level, pos.relative(face.getOpposite()), face);
    }

    //#if >=26.1.2
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks,
            BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        if (direction == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighborState, random);
    }
    //#else
    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }
    //#endif

    //#if >=1.21.1
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            handleClientUse(level, pos, player);
        }
        return InteractionResult.SUCCESS;
    }
    //#else
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            handleClientUse(level, pos, player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    //#endif

    private static void handleClientUse(Level level, BlockPos pos, Player player) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof RecipePanelBlockEntity panel && panel.hasSnapshot()) {
            if (player.isShiftKeyDown()) {
                NEIRecipePanels.client.openPanelConfig(pos);
            } else {
                NEIRecipePanels.client.openPanelRecipe(panel.getSnapshot(), false);
            }
        }
    }

    //#if >=1.21.1
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (player.isCreative() && level.getBlockEntity(pos) instanceof RecipePanelBlockEntity panel) {
            panel.suppressDrop();
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
    //#else
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (player.isCreative() && level.getBlockEntity(pos) instanceof RecipePanelBlockEntity panel) {
            panel.suppressDrop();
        }
        super.playerWillDestroy(level, pos, state, player);
    }
    //#endif

    //#if <=1.21.1
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            dropPanelItem(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
    //#endif

    public static void dropPanelItem(Level level, BlockPos pos) {
        if (level == null || level.isClientSide()) return;
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof RecipePanelBlockEntity panel && !panel.isDropSuppressed()) {
            ItemStack drop = panelStackFor(panel);
            if (!drop.isEmpty()) {
                spawnDrop(level, pos, drop);
            }
        }
    }

    /** GTNH spawns the panel itself at the block's centre, so the doTileDrops game rule does not stop it. */
    static void spawnDrop(Level level, BlockPos pos, ItemStack drop) {
        if (NEIRecipePanels.restoringBlocks.test(level)) return;
        ItemEntity item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, drop);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    /** GTNH isSideSolid: a flat face of an opaque block. Glass, ice and other see-through blocks hold no panel. */
    public static boolean holdsPanel(LevelReader level, BlockPos support, Direction face) {
        BlockState state = level.getBlockState(support);
        return state.canOcclude() && state.isFaceSturdy(level, support, face);
    }

    //#if >=26.1.2
    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return pickStack(level, pos);
    }
    //#elif >=1.21.1
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return pickStack(level, pos);
    }
    //#else
    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return pickStack(level, pos);
    }
    //#endif

    private static ItemStack pickStack(BlockGetter level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof RecipePanelBlockEntity panel) {
            ItemStack stack = panelStackFor(panel);
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }

    public static ItemStack panelStackFor(RecipePanelBlockEntity panel) {
        CompoundTag snapshot = panel.getSnapshot();
        if (snapshot == null) return ItemStack.EMPTY;
        CompoundTag settings = panel.getSettings();
        return RecipePanelItem.withData(snapshot, settings);
    }
}
