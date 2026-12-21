package gtnhqol.neirecipepanels.config;

import gtnhqol.neirecipepanels.NbtUtil;
import net.minecraft.nbt.CompoundTag;

/** Per-panel display options edited from the shift-right-click config screen. */
public final class PanelSettings {

    public static final int MAX_NAME = 48;

    public String customName = "";
    public boolean transparent = false;

    public static PanelSettings fromTag(CompoundTag tag) {
        PanelSettings settings = new PanelSettings();
        if (tag != null) {
            settings.customName = trim(NbtUtil.getString(tag, "name"));
            settings.transparent = NbtUtil.getBoolean(tag, "transparent", false);
        }
        return settings;
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        if (!customName.isEmpty()) {
            tag.putString("name", customName);
        }
        if (transparent) {
            tag.putBoolean("transparent", true);
        }
        return tag;
    }

    public boolean isEmpty() {
        return customName.isEmpty() && !transparent;
    }

    public static String trim(String name) {
        if (name == null) {
            return "";
        }
        return name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name;
    }
}
