package gtnhqol.neirecipepanels.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import gtnhqol.neirecipepanels.config.PanelSettings;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import net.minecraft.world.item.ItemStack;

/**
 * Pure logical-pixel layout for a recipe panel (matching GTNH's 176x176+ square panel geometry).
 */
public final class PanelLayout {

    public static final int MIN_SIDE = 176;
    public static final int MAX_SIDE = 512;
    public static final int TITLE_HEIGHT = 14;
    public static final int SLOT_SIZE = 18;
    public static final int BIG_SLOT_SIZE = 26;
    public static final int ARROW_W = 22;
    public static final int ARROW_H = 15;

    public final int side;
    public final String title;
    public final List<SlotBox> inputSlots;
    public final List<SlotBox> outputSlots;
    public final SlotBox catalystSlot;
    public final int arrowX;
    public final int arrowY;

    private PanelLayout(int side, String title, List<SlotBox> inputSlots, List<SlotBox> outputSlots,
            SlotBox catalystSlot, int arrowX, int arrowY) {
        this.side = side;
        this.title = title;
        this.inputSlots = Collections.unmodifiableList(inputSlots);
        this.outputSlots = Collections.unmodifiableList(outputSlots);
        this.catalystSlot = catalystSlot;
        this.arrowX = arrowX;
        this.arrowY = arrowY;
    }

    public static PanelLayout compute(RecipeSnapshot snapshot, PanelSettings settings) {
        String title = (settings != null && !settings.customName.isEmpty())
                ? settings.customName
                : (snapshot == null ? "" : snapshot.type());

        if (snapshot == null) {
            return new PanelLayout(MIN_SIDE, title, List.of(), List.of(), null, 0, 0);
        }

        List<RecipeSnapshot.SlotEntry> inputs = snapshot.inputs();
        List<RecipeSnapshot.SlotEntry> outputs = snapshot.outputs();

        int inCount = inputs.size();
        int outCount = outputs.size();

        boolean craftingLike = isCraftingTitle(snapshot.type()) && inCount <= 9;
        int inCols = craftingLike ? 3 : chooseCols(inCount, 3, 9);
        int inRows = craftingLike ? 3 : Math.max(1, (inCount + inCols - 1) / inCols);

        boolean bigOutput = outCount == 1;
        int outCols = bigOutput ? 1 : chooseCols(outCount, 1, 4);
        int outRows = bigOutput ? 1 : Math.max(1, (outCount + outCols - 1) / outCols);

        int inW = inCols * SLOT_SIZE;
        int inH = inRows * SLOT_SIZE;
        int outW = bigOutput ? BIG_SLOT_SIZE : outCols * SLOT_SIZE;
        int outH = bigOutput ? BIG_SLOT_SIZE : outRows * SLOT_SIZE;

        int gap = 10;
        int bodyW = inW + gap + ARROW_W + gap + outW;
        int bodyH = Math.max(inH, Math.max(outH, ARROW_H));

        int rawSide = Math.max(MIN_SIDE, Math.max(bodyW + 24, bodyH + TITLE_HEIGHT + 24));
        int side = Math.min(MAX_SIDE, rawSide);

        int startX = (side - bodyW) / 2;
        int contentTop = TITLE_HEIGHT + (side - TITLE_HEIGHT - bodyH) / 2;

        int inTop = contentTop + (bodyH - inH) / 2;
        int outTop = contentTop + (bodyH - outH) / 2;
        int arrowX = startX + inW + gap;
        int arrowY = contentTop + (bodyH - ARROW_H) / 2;
        int outStartX = arrowX + ARROW_W + gap;

        List<SlotBox> inBoxes = new ArrayList<>(inCols * inRows);
        int totalInSlots = craftingLike ? 9 : inCount;
        for (int i = 0; i < totalInSlots; i++) {
            int col = i % inCols;
            int row = i / inCols;
            int sx = startX + col * SLOT_SIZE;
            int sy = inTop + row * SLOT_SIZE;
            RecipeSnapshot.SlotEntry entry = i < inCount ? inputs.get(i) : null;
            ItemStack stack = entry == null ? ItemStack.EMPTY : RecipeSnapshot.resolveStack(entry);
            inBoxes.add(new SlotBox(sx, sy, SLOT_SIZE, false, entry, stack));
        }

        List<SlotBox> outBoxes = new ArrayList<>(outCount);
        for (int i = 0; i < outCount; i++) {
            int col = i % outCols;
            int row = i / outCols;
            int sx = outStartX + col * SLOT_SIZE;
            int sy = outTop + row * SLOT_SIZE;
            int size = bigOutput ? BIG_SLOT_SIZE : SLOT_SIZE;
            RecipeSnapshot.SlotEntry entry = outputs.get(i);
            ItemStack stack = RecipeSnapshot.resolveStack(entry);
            outBoxes.add(new SlotBox(sx, sy, size, bigOutput, entry, stack));
        }

        SlotBox catalyst = null;
        if (!snapshot.catalysts().isEmpty()) {
            RecipeSnapshot.SlotEntry catEntry = snapshot.catalysts().get(0);
            ItemStack catStack = RecipeSnapshot.resolveStack(catEntry);
            if (!catStack.isEmpty()) {
                catalyst = new SlotBox(8, side - SLOT_SIZE - 8, SLOT_SIZE, false, catEntry, catStack);
            }
        }

        return new PanelLayout(side, title, inBoxes, outBoxes, catalyst, arrowX, arrowY);
    }

    public ItemStack stackAt(int fx, int fy) {
        for (SlotBox box : inputSlots) {
            if (!box.stack().isEmpty() && box.contains(fx, fy)) return box.stack().copy();
        }
        for (SlotBox box : outputSlots) {
            if (!box.stack().isEmpty() && box.contains(fx, fy)) return box.stack().copy();
        }
        if (catalystSlot != null && !catalystSlot.stack().isEmpty() && catalystSlot.contains(fx, fy)) {
            return catalystSlot.stack().copy();
        }
        return ItemStack.EMPTY;
    }

    private static boolean isCraftingTitle(String title) {
        if (title == null) return false;
        String lower = title.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("crafting");
    }

    private static int chooseCols(int count, int preferred, int maxCols) {
        if (count <= 0) return 1;
        if (count <= preferred) return count;
        if (count <= preferred * preferred) return preferred;
        int sq = (int) Math.ceil(Math.sqrt(count));
        return Math.min(maxCols, Math.max(preferred, sq));
    }

    public record SlotBox(int x, int y, int size, boolean big, RecipeSnapshot.SlotEntry entry, ItemStack stack) {

        public boolean contains(int px, int py) {
            return px >= x && px < x + size && py >= y && py < y + size;
        }

        public float centerX() {
            return x + size * 0.5f;
        }

        public float centerY() {
            return y + size * 0.5f;
        }
    }
    /**
     * GTNH PanelFboManager.layout for NEI's drawing: the body is the union of the recipe's own box and whatever it paints
     * outside it, the panel is a square around that, and the body is centred under the title. {@code painted} is
     * {minX, minY, maxX, maxY} from the drawing's corner. Returns {side, x, y} to draw the recipe at.
     */
    static int[] around(int width, int height, int[] painted) {
        int minX = Math.min(0, painted[0]), minY = Math.min(0, painted[1]);
        int maxX = Math.max(width, painted[2]), maxY = Math.max(height, painted[3]);
        if (side(maxX - minX, maxY - minY) > 512) { // GTNH then keeps the box alone
            minX = 0;
            minY = 0;
            maxX = width;
            maxY = height;
        }
        int bodyW = maxX - minX, bodyH = maxY - minY, side = side(bodyW, bodyH);
        return new int[] { side, (side - bodyW) / 2 - minX, 14 + (side - 14 - bodyH) / 2 - minY };
    }

    private static int side(int bodyWidth, int bodyHeight) {
        return Math.max(176, Math.max(bodyWidth + 24, bodyHeight + 14 + 24));
    }

}
