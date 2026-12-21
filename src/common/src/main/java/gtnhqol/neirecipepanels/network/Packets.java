package gtnhqol.neirecipepanels.network;

import java.io.IOException;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.config.PanelSettings;
import gtnhqol.neirecipepanels.recipe.BoundedNbt;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
//#if >=1.21.1
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//#else
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//#endif

/**
 * The three packets: MakePanel (C2S), ConfigurePanel (C2S), and SyncConfig (S2C).
 */
public final class Packets {

    private Packets() {}

    private static byte[] encodeSnapshot(CompoundTag snapshot) {
        if (snapshot == null) return new byte[0];
        try {
            return BoundedNbt.encode(snapshot, BoundedNbt.MAX_BYTES);
        } catch (IOException e) {
            return new byte[0];
        }
    }

    //#if >=1.21.1
    /** C2S: imprint a recipe panel from NEI. */
    public record MakePanel(byte[] snapshotBytes) implements CustomPacketPayload {
        public static final Type<MakePanel> TYPE = new Type<>(NEIRecipePanels.id("make_panel"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MakePanel> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByteArray(p.snapshotBytes()),
                buf -> new MakePanel(buf.readByteArray(BoundedNbt.MAX_BYTES)));

        public static MakePanel of(CompoundTag snapshot) {
            return new MakePanel(encodeSnapshot(snapshot));
        }

        @Override
        public Type<MakePanel> type() {
            return TYPE;
        }
    }

    /** C2S: update a placed panel's custom name and background transparency. */
    public record ConfigurePanel(BlockPos pos, String name, boolean transparent) implements CustomPacketPayload {
        public static final Type<ConfigurePanel> TYPE = new Type<>(NEIRecipePanels.id("configure_panel"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ConfigurePanel> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBlockPos(p.pos());
                    buf.writeUtf(PanelSettings.trim(p.name()), PanelSettings.MAX_NAME);
                    buf.writeBoolean(p.transparent());
                },
                buf -> new ConfigurePanel(buf.readBlockPos(), buf.readUtf(PanelSettings.MAX_NAME), buf.readBoolean()));

        @Override
        public Type<ConfigurePanel> type() {
            return TYPE;
        }
    }

    /** S2C: sync server imprint policy to client so the NEI button reflects it. */
    public record SyncConfig(int panelModeOrdinal, boolean consumeInCreative) implements CustomPacketPayload {
        public static final Type<SyncConfig> TYPE = new Type<>(NEIRecipePanels.id("sync_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncConfig> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.panelModeOrdinal());
                    buf.writeBoolean(p.consumeInCreative());
                },
                buf -> new SyncConfig(buf.readByte(), buf.readBoolean()));

        public static SyncConfig current() {
            return new SyncConfig(PanelConfig.Server.panelMode.ordinal(), PanelConfig.Server.consumeInCreative);
        }

        @Override
        public Type<SyncConfig> type() {
            return TYPE;
        }
    }
    //#else
    public static final ResourceLocation MAKE_PANEL = NEIRecipePanels.id("make_panel");
    public static final ResourceLocation CONFIGURE_PANEL = NEIRecipePanels.id("configure_panel");
    public static final ResourceLocation SYNC_CONFIG = NEIRecipePanels.id("sync_config");

    public record MakePanel(byte[] snapshotBytes) {
        public static MakePanel of(CompoundTag snapshot) {
            return new MakePanel(encodeSnapshot(snapshot));
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeByteArray(snapshotBytes);
        }

        public static MakePanel read(FriendlyByteBuf buf) {
            return new MakePanel(buf.readByteArray(BoundedNbt.MAX_BYTES));
        }
    }

    public record ConfigurePanel(BlockPos pos, String name, boolean transparent) {
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeUtf(PanelSettings.trim(name), PanelSettings.MAX_NAME);
            buf.writeBoolean(transparent);
        }

        public static ConfigurePanel read(FriendlyByteBuf buf) {
            return new ConfigurePanel(buf.readBlockPos(), buf.readUtf(PanelSettings.MAX_NAME), buf.readBoolean());
        }
    }

    public record SyncConfig(int panelModeOrdinal, boolean consumeInCreative) {
        public static SyncConfig current() {
            return new SyncConfig(PanelConfig.Server.panelMode.ordinal(), PanelConfig.Server.consumeInCreative);
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeByte(panelModeOrdinal);
            buf.writeBoolean(consumeInCreative);
        }

        public static SyncConfig read(FriendlyByteBuf buf) {
            return new SyncConfig(buf.readByte(), buf.readBoolean());
        }
    }
    //#endif
}
