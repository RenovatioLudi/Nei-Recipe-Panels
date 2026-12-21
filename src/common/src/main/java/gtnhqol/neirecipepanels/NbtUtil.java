package gtnhqol.neirecipepanels;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Version-independent helpers for reading CompoundTag and ListTag across 1.20.1 - 26.4. */
public final class NbtUtil {

    private NbtUtil() {}

    public static String getString(CompoundTag tag, String key) {
        //#if >=26.1.2
        return tag.getStringOr(key, "");
        //#else
        return tag.getString(key);
        //#endif
    }

    public static int getInt(CompoundTag tag, String key, int fallback) {
        //#if >=26.1.2
        return tag.getIntOr(key, fallback);
        //#else
        return tag.contains(key, Tag.TAG_INT) ? tag.getInt(key) : fallback;
        //#endif
    }

    public static int[] getIntArray(CompoundTag tag, String key) {
        //#if >=26.1.2
        return tag.getIntArray(key).orElse(new int[0]);
        //#else
        return tag.contains(key, Tag.TAG_INT_ARRAY) ? tag.getIntArray(key) : new int[0];
        //#endif
    }

    public static float getFloat(CompoundTag tag, String key, float fallback) {
        //#if >=26.1.2
        return tag.getFloatOr(key, fallback);
        //#else
        return tag.contains(key, Tag.TAG_FLOAT) ? tag.getFloat(key) : fallback;
        //#endif
    }

    public static boolean getBoolean(CompoundTag tag, String key, boolean fallback) {
        //#if >=26.1.2
        return tag.getBooleanOr(key, fallback);
        //#else
        return tag.contains(key, Tag.TAG_BYTE) ? tag.getBoolean(key) : fallback;
        //#endif
    }

    public static CompoundTag getCompound(CompoundTag tag, String key) {
        //#if >=26.1.2
        return tag.getCompound(key).orElse(null);
        //#else
        return tag.contains(key, Tag.TAG_COMPOUND) ? tag.getCompound(key) : null;
        //#endif
    }

    public static ListTag getCompoundList(CompoundTag tag, String key) {
        //#if >=26.1.2
        return tag.getList(key).orElse(null);
        //#else
        return tag.contains(key, Tag.TAG_LIST) ? tag.getList(key, Tag.TAG_COMPOUND) : null;
        //#endif
    }

    public static CompoundTag getCompoundAt(ListTag list, int index) {
        //#if >=26.1.2
        return list.getCompound(index).orElse(null);
        //#else
        return list.getCompound(index);
        //#endif
    }

    public static boolean hasInt(CompoundTag tag, String key) {
        //#if >=26.1.2
        return tag.getInt(key).isPresent();
        //#else
        return tag.contains(key, Tag.TAG_INT);
        //#endif
    }

    public static boolean hasString(CompoundTag tag, String key) {
        //#if >=26.1.2
        return tag.getString(key).isPresent();
        //#else
        return tag.contains(key, Tag.TAG_STRING);
        //#endif
    }

    public static boolean hasCompound(CompoundTag tag, String key) {
        //#if >=26.1.2
        return tag.getCompound(key).isPresent();
        //#else
        return tag.contains(key, Tag.TAG_COMPOUND);
        //#endif
    }

    public static boolean isCompoundTag(Tag tag) {
        return tag instanceof CompoundTag;
    }
}
