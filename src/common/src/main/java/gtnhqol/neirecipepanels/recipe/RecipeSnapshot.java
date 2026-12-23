package gtnhqol.neirecipepanels.recipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import gtnhqol.neirecipepanels.NbtUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Durable recipe panel document: NEI Rewrite {@code RecipeId} string, tab title, and selected stacks for inputs,
 * outputs, and catalysts.
 */
public final class RecipeSnapshot {

    public static final int VERSION = 1;
    public static final int MAX_SLOTS = 256;
    private static final int MAX_RECIPE_ID = 12000;
    private static final int MAX_TITLE = 256;
    private static final int MAX_ITEM_ID = 256;
    private static final int MAX_CATALYSTS = 4;

    //#if >=1.21.1
    /** Set by the client: item data (potions, enchantments) is read and written with the world's registries. */
    public static java.util.function.Supplier<net.minecraft.core.HolderLookup.Provider> registries = () -> null;
    //#endif

    private final CompoundTag document;
    private final String recipeId;
    private final String type;
    private final List<SlotEntry> inputs;
    private final List<SlotEntry> outputs;
    private final List<SlotEntry> catalysts;
    private final int[] selection;

    private RecipeSnapshot(CompoundTag document, String recipeId, String type,
            List<SlotEntry> inputs, List<SlotEntry> outputs, List<SlotEntry> catalysts, int[] selection) {
        this.document = document.copy();
        this.selection = selection;
        this.recipeId = recipeId;
        this.type = type;
        this.inputs = Collections.unmodifiableList(inputs);
        this.outputs = Collections.unmodifiableList(outputs);
        this.catalysts = Collections.unmodifiableList(catalysts);
    }

    public static RecipeSnapshot create(String recipeId, String type,
            List<SlotEntry> inputs, List<SlotEntry> outputs, List<SlotEntry> catalysts, int[] selection) {
        CompoundTag tag = new CompoundTag();
        if (selection != null && selection.length > 0 && selection.length <= MAX_SLOTS) {
            tag.putIntArray("sel", selection);
        }
        tag.putInt("ver", VERSION);
        tag.putString("recipeId", recipeId == null ? "" : recipeId);
        tag.putString("type", trim(type, MAX_TITLE));
        tag.put("inputs", writeSlots(inputs));
        tag.put("outputs", writeSlots(outputs));
        if (catalysts != null && !catalysts.isEmpty()) {
            List<SlotEntry> capped = catalysts.size() > MAX_CATALYSTS ? catalysts.subList(0, MAX_CATALYSTS) : catalysts;
            tag.put("catalysts", writeSlots(capped));
        }
        return read(tag);
    }

    public static RecipeSnapshot read(CompoundTag tag) {
        if (tag == null) return null;
        if (!NbtUtil.hasInt(tag, "ver") || NbtUtil.getInt(tag, "ver", -1) != VERSION) return null;
        if (!NbtUtil.hasString(tag, "recipeId") || !NbtUtil.hasString(tag, "type")) return null;
        String recipeId = NbtUtil.getString(tag, "recipeId");
        String type = NbtUtil.getString(tag, "type");
        if (!isValidRecipeId(recipeId) || type.isEmpty() || type.length() > MAX_TITLE) return null;
        if (!BoundedNbt.isWithinLimit(tag, BoundedNbt.MAX_BYTES)) return null;

        List<SlotEntry> inputs = readSlots(tag, "inputs", MAX_SLOTS);
        List<SlotEntry> outputs = readSlots(tag, "outputs", MAX_SLOTS);
        if (inputs == null || outputs == null || outputs.isEmpty()) return null;

        List<SlotEntry> catalysts = List.of();
        if (tag.contains("catalysts")) {
            List<SlotEntry> parsed = readSlots(tag, "catalysts", MAX_CATALYSTS);
            if (parsed == null) return null;
            catalysts = parsed;
        }
        int[] sel = tag.contains("sel") ? NbtUtil.getIntArray(tag, "sel") : new int[0];
        if (sel.length > MAX_SLOTS) return null;
        return new RecipeSnapshot(tag, recipeId, type, inputs, outputs, catalysts, sel);
    }

    public static CompoundTag sanitize(CompoundTag raw, int maxSlots, int maxBytes) {
        if (raw == null || NbtUtil.getInt(raw, "ver", -1) != VERSION) return null;
        int byteLimit = Math.min(maxBytes, BoundedNbt.MAX_BYTES);
        if (!BoundedNbt.isWithinLimit(raw, byteLimit)) return null;
        RecipeSnapshot parsed = read(raw);
        if (parsed == null) return null;
        if (parsed.inputs.size() > maxSlots || parsed.outputs.size() > maxSlots) return null;
        RecipeSnapshot clean = create(parsed.recipeId, parsed.type, parsed.inputs, parsed.outputs, parsed.catalysts, parsed.selection);
        if (clean == null) return null;
        CompoundTag out = clean.toTag();
        return BoundedNbt.isWithinLimit(out, byteLimit) ? out : null;
    }

    public static boolean isValidRecipeId(String text) {
        if (text == null || text.isEmpty() || text.length() > MAX_RECIPE_ID) return false;
        int bar = text.lastIndexOf('|');
        if (bar < 0 || bar == text.length() - 1) return false;
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) return false;
        }
        return true;
    }

    public String recipeId() {
        return recipeId;
    }

    /** One saved alternative index per input slot of NEI's RecipeInfo, as NEI's currentSelection gave it. */
    public int[] selection() {
        return selection.clone();
    }

    public String type() {
        return type;
    }

    public List<SlotEntry> inputs() {
        return inputs;
    }

    public List<SlotEntry> outputs() {
        return outputs;
    }

    public List<SlotEntry> catalysts() {
        return catalysts;
    }

    public CompoundTag toTag() {
        return document.copy();
    }

    public ItemStack firstOutputStack() {
        for (SlotEntry entry : outputs) {
            ItemStack stack = resolveStack(entry);
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }

    public static SlotEntry fromStack(ItemStack stack, boolean consumed, float chance, int altIndex) {
        if (stack == null || stack.isEmpty()) return null;
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        int count = Math.max(1, stack.getCount());
        return new SlotEntry(itemId, count, consumed, chance, altIndex, dataOf(stack));
    }

    /** The stack's own data, which GTNH keeps too (StackIdentity.java:34-42): potion, enchantments, fireworks, names. */
    private static CompoundTag dataOf(ItemStack stack) {
        //#if >=1.21.1
        net.minecraft.core.HolderLookup.Provider lookup = registries.get();
        if (lookup == null || stack.getComponentsPatch().isEmpty()) return null;
        return net.minecraft.core.component.DataComponentPatch.CODEC
                .encodeStart(lookup.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), stack.getComponentsPatch())
                .result().map(t -> t instanceof CompoundTag c ? c : null).orElse(null);
        //#else
        return stack.getTag() == null ? null : stack.getTag().copy();
        //#endif
    }

    public static ItemStack resolveStack(SlotEntry entry) {
        if (entry == null || entry.itemId() == null || entry.itemId().isEmpty()) return ItemStack.EMPTY;
        //#if >=26.1.2
        Identifier key = Identifier.tryParse(entry.itemId());
        if (key == null) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.getValue(key);
        //#elif >=1.21.1
        ResourceLocation key = ResourceLocation.tryParse(entry.itemId());
        if (key == null) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(key);
        //#else
        ResourceLocation key = ResourceLocation.tryParse(entry.itemId());
        if (key == null) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(key);
        //#endif
        if (item == Items.AIR) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item, Math.max(1, entry.count()));
        if (entry.data() != null) {
            //#if >=1.21.1
            net.minecraft.core.HolderLookup.Provider lookup = registries.get();
            if (lookup != null) {
                net.minecraft.core.component.DataComponentPatch.CODEC
                        .parse(lookup.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), entry.data())
                        .result().ifPresent(stack::applyComponents);
            }
            //#else
            stack.setTag(entry.data().copy());
            //#endif
        }
        return stack;
    }

    private static List<SlotEntry> readSlots(CompoundTag parent, String key, int maxCount) {
        ListTag list = NbtUtil.getCompoundList(parent, key);
        if (list == null || list.size() > maxCount) return null;
        List<SlotEntry> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = NbtUtil.getCompoundAt(list, i);
            if (tag == null) return null;
            SlotEntry entry = SlotEntry.read(tag);
            if (entry == null) return null;
            out.add(entry);
        }
        return out;
    }

    private static ListTag writeSlots(List<SlotEntry> slots) {
        ListTag list = new ListTag();
        if (slots != null) {
            for (SlotEntry slot : slots) {
                if (slot != null) list.add(slot.write());
            }
        }
        return list;
    }

    private static String trim(String text, int max) {
        if (text == null) return "";
        String t = text.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RecipeSnapshot s && document.equals(s.document);
    }

    @Override
    public int hashCode() {
        return document.hashCode();
    }

    public record SlotEntry(String itemId, int count, boolean consumed, float chance, int altIndex, CompoundTag data) {

        public boolean isChanced() {
            return Float.isNaN(chance) || chance < 1.0f;
        }

        public CompoundTag write() {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", itemId);
            tag.putInt("c", Math.max(1, count));
            if (!consumed) tag.putBoolean("nc", true);
            if (Float.isNaN(chance)) tag.putFloat("ch", -1.0f);
            else if (chance < 1.0f && chance >= 0.0f) tag.putFloat("ch", chance);
            if (altIndex > 0) tag.putInt("alt", altIndex);
            if (data != null) tag.put("tag", data.copy());
            return tag;
        }

        public static SlotEntry read(CompoundTag tag) {
            if (!NbtUtil.hasString(tag, "id")) return null;
            String id = NbtUtil.getString(tag, "id");
            if (id.isEmpty() || id.length() > MAX_ITEM_ID) return null;
            int count = NbtUtil.getInt(tag, "c", 1);
            if (count <= 0 || count > 999999) return null;
            boolean consumed = !NbtUtil.getBoolean(tag, "nc", false);
            float rawChance = NbtUtil.getFloat(tag, "ch", 1.0f);
            float chance = rawChance < 0.0f ? Float.NaN : Math.min(1.0f, rawChance);
            int alt = Math.max(0, NbtUtil.getInt(tag, "alt", 0));
            CompoundTag data = tag.get("tag") instanceof CompoundTag c ? c : null;
            return new SlotEntry(id, count, consumed, chance, alt, data);
        }
    }
}
