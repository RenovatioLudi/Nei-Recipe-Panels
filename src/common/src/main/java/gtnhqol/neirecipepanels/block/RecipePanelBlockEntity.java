package gtnhqol.neirecipepanels.block;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.NbtUtil;
import gtnhqol.neirecipepanels.config.PanelSettings;
import net.minecraft.core.BlockPos;
//#if >=26.4
import net.minecraft.core.HolderGetter;
//#elif >=1.21.1
import net.minecraft.core.HolderLookup;
//#endif
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
//#if >=26.1.2
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//#endif

/** BlockEntity holding a hung panel's recipe snapshot and per-panel display settings. */
public class RecipePanelBlockEntity extends BlockEntity {

    private static final String TAG_SNAPSHOT = "snapshot";
    private static final String TAG_SETTINGS = "cfg";

    private CompoundTag snapshot;
    private CompoundTag settings;
    private long contentVersion;
    private boolean dropSuppressed;

    public RecipePanelBlockEntity(BlockPos pos, BlockState state) {
        super(NEIRecipePanels.recipePanelBlockEntity, pos, state);
    }

    public boolean hasSnapshot() {
        return snapshot != null;
    }

    public void suppressDrop() {
        dropSuppressed = true;
    }

    public boolean isDropSuppressed() {
        return dropSuppressed;
    }

    public long contentVersion() {
        return contentVersion;
    }

    public CompoundTag getSnapshot() {
        return copy(snapshot);
    }

    public void setSnapshot(CompoundTag snapshot) {
        this.snapshot = copy(snapshot);
        markChanged();
    }

    public CompoundTag getSettings() {
        return copy(settings);
    }

    public PanelSettings settings() {
        return PanelSettings.fromTag(settings);
    }

    public void setSettings(CompoundTag settings) {
        this.settings = copySettings(settings);
        markChanged();
    }

    public void setData(CompoundTag snapshot, CompoundTag settings) {
        this.snapshot = copy(snapshot);
        this.settings = copySettings(settings);
        markChanged();
    }

    private void markChanged() {
        contentVersion++;
        if (level == null || !level.isClientSide()) {
            setChanged();
        }
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        }
    }

    private static CompoundTag copy(CompoundTag tag) {
        return tag == null ? null : tag.copy();
    }

    private static CompoundTag copySettings(CompoundTag settings) {
        return settings == null || settings.isEmpty() ? null : settings.copy();
    }

    //#if >=26.1.2
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null && !level.isClientSide() && !dropSuppressed) {
            ItemStack drop = RecipePanelBlock.panelStackFor(this);
            if (!drop.isEmpty()) {
                RecipePanelBlock.spawnDrop(level, pos, drop);
            }
            dropSuppressed = true;
        }
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        snapshot = input.read(TAG_SNAPSHOT, CompoundTag.CODEC).map(CompoundTag::copy).orElse(null);
        settings = input.read(TAG_SETTINGS, CompoundTag.CODEC).map(RecipePanelBlockEntity::copySettings).orElse(null);
        contentVersion++;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (snapshot != null) {
            output.store(TAG_SNAPSHOT, CompoundTag.CODEC, snapshot.copy());
        }
        if (settings != null) {
            output.store(TAG_SETTINGS, CompoundTag.CODEC, settings.copy());
        }
    }
    //#elif >=1.21.1
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        snapshot = copy(NbtUtil.getCompound(tag, TAG_SNAPSHOT));
        settings = copySettings(NbtUtil.getCompound(tag, TAG_SETTINGS));
        contentVersion++;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeSyncTag(tag);
    }
    //#else
    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        snapshot = copy(NbtUtil.getCompound(tag, TAG_SNAPSHOT));
        settings = copySettings(NbtUtil.getCompound(tag, TAG_SETTINGS));
        contentVersion++;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        writeSyncTag(tag);
    }
    //#endif

    private CompoundTag writeSyncTag(CompoundTag tag) {
        tag.remove(TAG_SNAPSHOT);
        tag.remove(TAG_SETTINGS);
        if (snapshot != null) {
            tag.put(TAG_SNAPSHOT, snapshot.copy());
        }
        if (settings != null) {
            tag.put(TAG_SETTINGS, settings.copy());
        }
        return tag;
    }

    //#if >=26.4
    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return writeSyncTag(new CompoundTag());
    }
    //#elif >=1.21.1
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return writeSyncTag(new CompoundTag());
    }
    //#else
    @Override
    public CompoundTag getUpdateTag() {
        return writeSyncTag(new CompoundTag());
    }
    //#endif

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
