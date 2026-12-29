package gtnhqol.neirecipepanels.client;

//#if <=1.21.1
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

import codechicken.nei.api.RecipeDrawing;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.nio.ByteBuffer;
import java.util.function.Consumer;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.config.PanelSettings;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;

/**
 * Draws a saved recipe once with NEI's RecipeDrawing into an offscreen texture and hands that texture to the wall
 * panel renderer (1.20.1 and 1.21.1). GTNH does the same with a framebuffer (PanelFboManager).
 * <p>
 * Each panel is drawn from the client tick, never inside the world render, so the framebuffer switch cannot disturb the
 * frame. The picture is static: NEI draws its arrows empty (animationTime 0), as GTNH freezes progress bars.
 * This class names NEI classes: call it only after checking that NEI is loaded.
 */
public final class PanelTextures {

    private static final int MAX_PANELS = 128;          // GTNH PanelFboManager.MAX_PANELS
    private static final int MAX_SIDE = 512;            // GTNH panel MAX_SIDE
    private static final int TITLE_HEIGHT = 14;         // GTNH TITLE_HEIGHT
    private static final int MEASURE_PADDING = 64;      // GTNH MEASURE_PADDING
    private static final long EVICT_AFTER_NS = 10_000_000_000L;
    private static final int TEXT_OPAQUE = 0xFF404040;  // stand-in for NEI's ColorUtils.textGray
    private static final int TEXT_TRANSPARENT = 0xFFFFFFFF;
    private static final ResourceLocation BG = ResourceLocation.tryParse("notenoughitems:textures/gui/recipebg.png");
    private static final int BG_SRC_W = 176, BG_SRC_H = 166, BG_BORDER = 5, BG_TEX = 256;
    private static final int BG_MARGIN = 4;            // GTNH PanelBackdrop: recipebg.png has a 4 px transparent margin

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>(16, 0.75f, true);
    private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
    private static int counter;
    private static int animationFrames;
    private static long animationNanos;   // CPU time spent redrawing for animation, for the benchmark
    private static long nanosAtLastTick;
    private static final long ANIMATION_BUDGET_NS = 2_000_000; // GTNH PanelFboManager.FRAME_BUDGET_NS
    private static TextureTarget scratch;
    private static final long QUEUE_BUDGET_NS = 4_000_000; // GTNH draws for 2 ms a frame; this runs once a tick
    private static final int QUEUE_PER_TICK = 4;
    private static Object level;

    private PanelTextures() {}

    private static final class Entry {
        final String key;
        final RecipeSnapshot snapshot;
        final PanelSettings settings;
        TextureTarget target;
        PanelTexture texture;
        ResourceLocation location;
        String renderedStatus;
        boolean failed;
        /** Over the texture budget: no picture until another panel's is dropped. */
        boolean capacityLimited;
        long bytes;
        int[] area;
        boolean animate;
        long animatedAt;
        long lastUsed = System.nanoTime();

        Entry(String key, RecipeSnapshot snapshot, PanelSettings settings) {
            this.key = key;
            this.snapshot = snapshot;
            this.settings = settings;
        }
    }

    /** A texture that borrows the framebuffer's colour attachment. */
    private static final class PanelTexture extends AbstractTexture {
        private final RenderTarget target;

        PanelTexture(RenderTarget target) {
            this.target = target;
        }

        @Override
        public int getId() {
            return target.getColorTextureId();
        }

        @Override
        public void load(ResourceManager manager) throws IOException {}

        @Override
        public void releaseId() {}

        /** The render type asks for nearest sampling; GTNH samples its mipmapped panel linearly (PanelTexture). */
        @Override
        public void setFilter(boolean blur, boolean mipmap) {
            bind();
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        }
    }

    /** Redraws this picture on the next tick, so its items animate. GTNH does that for panels within 3 blocks. */
    public static void animate(RecipeSnapshot snapshot, PanelSettings settings) {
        Entry e = ENTRIES.get(key(snapshot, settings));
        if (e != null) e.animate = true;
    }

    /** How many times a picture was redrawn for animation; the smoke test reads it. */
    public static int animationFrames() {
        return animationFrames;
    }

    public static long animationNanos() {
        return animationNanos;
    }

    /** True when drawing this panel was tried and failed (too large for a panel, or NEI threw). */
    public static boolean failed(RecipeSnapshot snapshot, PanelSettings settings) {
        Entry e = ENTRIES.get(key(snapshot, settings));
        return e != null && e.failed;
    }

    /** The stack drawn at (u, v) of the picture, both 0 to 1 from its top left; empty while there is no picture. */
    public static ItemStack stackAt(RecipeSnapshot snapshot, PanelSettings settings, float u, float v) {
        Entry e = ENTRIES.get(key(snapshot, settings));
        if (e == null || e.failed || e.location == null || e.area == null) return ItemStack.EMPTY;
        RecipeDrawing drawing = NeiBridge.drawing(e.snapshot);
        if (drawing == null) return ItemStack.EMPTY;
        int[] at = PanelLayout.around(drawing.width(), drawing.height(), e.area);
        return drawing.hoveredStack((int) (u * at[0]) - at[1], (int) (v * at[0]) - at[2]).orElse(ItemStack.EMPTY);
    }

    /** True when this panel has no picture because {@link #MAX_PANELS} others have one. */
    public static boolean full(RecipeSnapshot snapshot, PanelSettings settings) {
        String key = key(snapshot, settings);
        if (!ENTRIES.containsKey(key)) return ENTRIES.size() >= MAX_PANELS;
        Entry e = ENTRIES.get(key);
        if (e.capacityLimited) e.lastUsed = System.nanoTime();
        return e.capacityLimited;
    }

    /** True when a mipmapped picture of {@code px} by {@code px} does not fit GTNH's textureBudgetMB; marks the entry. */
    private static boolean overBudget(Entry e, int px) {
        long bytes = 0;
        for (int size = px; size > 0; size /= 2) bytes += (long) size * size * 4;
        long used = 0;
        for (Entry other : ENTRIES.values()) {
            if (other != e && other.target != null) used += other.bytes;
        }
        e.capacityLimited = used + bytes > PanelConfig.Client.textureBudgetMB * 1024L * 1024L;
        if (!e.capacityLimited) e.bytes = bytes;
        return e.capacityLimited;
    }

    private static String key(RecipeSnapshot snapshot, PanelSettings settings) {
        return snapshot.recipeId() + "#" + java.util.Arrays.toString(snapshot.selection()) + "#" + settings.customName
                + "#" + settings.transparent + "#" + PanelConfig.Client.supersample;
    }

    /** The finished texture for this panel, or null while it is not drawn yet (it is queued). */
    public static ResourceLocation get(RecipeSnapshot snapshot, PanelSettings settings) {
        String key = key(snapshot, settings);
        Entry e = ENTRIES.get(key);
        if (e == null) {
            if (ENTRIES.size() >= MAX_PANELS) return null;
            e = new Entry(key, snapshot, settings);
            ENTRIES.put(key, e);
            QUEUE.add(key);
            return null;
        }
        e.lastUsed = System.nanoTime();
        return e.failed ? null : e.location;
    }

    /** Called every client tick: draws at most one queued panel and redraws one whose NEI status changed. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // GTNH draws every picture again after a world change and a resource reload (pack, language, F3+T)
        if (level != mc.level || PanelClient.reloading(mc)) {
            clear();
            level = mc.level;
            if (PanelClient.reloading(mc)) return;
        }
        long now = System.nanoTime();
        boolean freed = false;
        for (Iterator<Entry> it = ENTRIES.values().iterator(); it.hasNext();) {
            Entry e = it.next();
            if (now - e.lastUsed > EVICT_AFTER_NS) {
                release(e);
                it.remove();
                freed = true;
            }
        }
        if (freed) {
            for (Entry e : ENTRIES.values()) {
                if (e.capacityLimited) QUEUE.add(e.key);
            }
        }
        String key = QUEUE.poll();
        if (key == null) {
            // A drawing's status can change after a recipe reload: draw again when it did.
            for (Entry e : ENTRIES.values()) {
                if (e.renderedStatus != null && !e.failed) {
                    RecipeDrawing d = NeiBridge.drawing(e.snapshot);
                    if (d != null && !d.status().name().equals(e.renderedStatus)) {
                        e.area = null;
                        key = e.key;
                        break;
                    }
                }
            }
        }
        Entry queued = key == null ? null : ENTRIES.get(key);
        if (queued != null) draw(mc, queued);
        // more of the waiting panels while there is time, as GTNH does
        for (int more = 1; more < QUEUE_PER_TICK && System.nanoTime() - now < QUEUE_BUDGET_NS
                && (key = QUEUE.poll()) != null; more++) {
            Entry next = ENTRIES.get(key);
            if (next != null) draw(mc, next);
        }
        // GTNH re-renders the items of the panels the player stands near, once a tick, and stops at 2 ms of work; the
        // ones left out go first the next time
        List<Entry> near = new ArrayList<>();
        for (Entry e : ENTRIES.values()) {
            if (e.animate && e != queued && !e.failed && e.location != null) near.add(e);
            e.animate = false;
        }
        near.sort(Comparator.comparingLong(e -> e.animatedAt));
        long spent = animationNanos - nanosAtLastTick; // what the last tick's redraws still cost after it
        nanosAtLastTick = animationNanos;
        for (Entry e : near) {
            long start = System.nanoTime();
            e.animatedAt = start;
            animationFrames++;
            draw(mc, e);
            long took = System.nanoTime() - start;
            animationNanos += took;
            spent += took;
            if (spent >= ANIMATION_BUDGET_NS) break;
        }
    }

    private static void draw(Minecraft mc, Entry e) {
        try {
            render(mc, e);
        } catch (RuntimeException | LinkageError ex) {
            NEIRecipePanels.LOG.warn("Could not draw recipe panel {}", e.snapshot.recipeId(), ex);
            e.failed = true;
        }
    }

    public static void clear() {
        for (Entry e : ENTRIES.values()) release(e);
        ENTRIES.clear();
        QUEUE.clear();
        level = null; // don't keep a left world in memory
    }

    private static void release(Entry e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.location != null) mc.getTextureManager().release(e.location);
        if (e.target != null) e.target.destroyBuffers();
        e.target = null;
        e.location = null;
    }

    private static void render(Minecraft mc, Entry e) {
        RecipeDrawing drawing = NeiBridge.drawing(e.snapshot);
        if (drawing == null) {
            e.failed = true;
            return;
        }
        RecipeDrawing.Status status = drawing.status();
        e.renderedStatus = status.name();
        if (status == RecipeDrawing.Status.MISSING || status == RecipeDrawing.Status.LOADING) {
            // The renderer shows its status text; keep any old picture out of the way.
            release(e);
            e.renderedStatus = status.name();
            return;
        }

        // GTNH also measures what the handler paints outside its box (PanelFboManager.measureDrawnArea)
        if (e.area == null) e.area = measure(mc, drawing);
        int[] at = PanelLayout.around(drawing.width(), drawing.height(), e.area);
        int side = at[0], ox = at[1], oy = at[2];
        if (side > MAX_SIDE) {
            e.failed = true;
            return;
        }
        int px = side * PanelConfig.Client.supersample;

        if (e.target != null && e.target.width != px) release(e);
        if (e.target == null) {
            if (overBudget(e, px)) return;
            e.target = new TextureTarget(px, px, true, Minecraft.ON_OSX);
            e.texture = new PanelTexture(e.target);
            e.location = NEIRecipePanels.id("dynamic/panel_" + (counter++));
            mc.getTextureManager().register(e.location, e.texture);
        }
        paint(mc, e.target, side, g -> {
            Font font = mc.font;
            if (!e.settings.transparent) drawBackdrop(g, side);
            String title = e.settings.customName.isEmpty() ? drawing.title() : e.settings.customName;
            if (title != null && !title.isEmpty()) {
                String trimmed = font.plainSubstrByWidth(title, side - 16);
                g.drawString(font, trimmed, (side - font.width(trimmed)) / 2, 5,
                        e.settings.transparent ? TEXT_TRANSPARENT : TEXT_OPAQUE, false);
            }
            drawing.draw(g, ox, oy, 0);
        });
        e.texture.bind();
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
    }

    /** Draws into a target of {@code side} by {@code side} GUI units, then puts the main framebuffer back. */
    private static void paint(Minecraft mc, RenderTarget target, int side, Consumer<GuiGraphics> painter) {
        target.setClearColor(0f, 0f, 0f, 0f);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0f, side, side, 0f, 1000f, 21000f),
                VertexSorting.ORTHOGRAPHIC_Z);
        PanelModelView.push();
        RenderSystem.applyModelViewMatrix();
        try {
            Lighting.setupFor3DItems();
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            painter.accept(g);
            g.flush();
        } finally {
            PanelModelView.pop();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            target.unbindWrite();
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    /**
     * What the drawing really paints, as {minX, minY, maxX, maxY} from its own top-left corner. Falls back to NEI's box
     * when nothing shows up.
     */
    private static int[] measure(Minecraft mc, RecipeDrawing drawing) {
        if (scratch == null) {
            scratch = new TextureTarget(MAX_SIDE, MAX_SIDE, true, Minecraft.ON_OSX);
        }
        paint(mc, scratch, MAX_SIDE, g -> drawing.draw(g, MEASURE_PADDING, MEASURE_PADDING, 0));
        ByteBuffer pixels = MemoryUtil.memAlloc(MAX_SIDE * MAX_SIDE * 4);
        try {
            RenderSystem.bindTexture(scratch.getColorTextureId());
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            int minX = MAX_SIDE, minY = MAX_SIDE, maxX = 0, maxY = 0;
            for (int row = 0; row < MAX_SIDE; row++) {
                for (int x = 0; x < MAX_SIDE; x++) {
                    if (pixels.get((row * MAX_SIDE + x) * 4 + 3) == 0) continue;
                    int y = MAX_SIDE - 1 - row; // GL rows run bottom up
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x + 1);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y + 1);
                }
            }
            if (maxX <= minX) return new int[] { 0, 0, drawing.width(), drawing.height() };
            return new int[] { minX - MEASURE_PADDING, minY - MEASURE_PADDING,
                    maxX - MEASURE_PADDING, maxY - MEASURE_PADDING };
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    /** NEI's recipe backdrop as a 9-slice, GTNH PanelBackdrop: 5 px border of a 176x166 source. */
    private static void drawBackdrop(GuiGraphics g, int side) {
        int b = Math.min(BG_BORDER, side / 2);
        int[] dx = { 0, b, side - b, side };
        int[] sx = { BG_MARGIN, BG_MARGIN + BG_BORDER, BG_MARGIN + BG_SRC_W - BG_BORDER, BG_MARGIN + BG_SRC_W };
        int[] sy = { BG_MARGIN, BG_MARGIN + BG_BORDER, BG_MARGIN + BG_SRC_H - BG_BORDER, BG_MARGIN + BG_SRC_H };
        for (int ix = 0; ix < 3; ix++) {
            for (int iy = 0; iy < 3; iy++) {
                g.blit(BG, dx[ix], dx[iy], dx[ix + 1] - dx[ix], dx[iy + 1] - dx[iy],
                        sx[ix], sy[iy], sx[ix + 1] - sx[ix], sy[iy + 1] - sy[iy], BG_TEX, BG_TEX);
            }
        }
    }
//#elif 26.1.2 26.2 26.3 26.4
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

import codechicken.nei.api.RecipeDrawing;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.config.PanelSettings;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;

/**
 * Draws a saved recipe once with NEI's RecipeDrawing into an offscreen texture and hands that texture to the wall
 * panel renderer (26.2). The GUI there is recorded first and drawn later, so this keeps a private GuiRenderState and
 * GuiRenderer, and points the renderer at our own target for the one draw.
 * This class names NEI classes: call it only after checking that NEI is loaded.
 */
public final class PanelTextures {

    private static final int MAX_PANELS = 128;
    private static final int MAX_SIDE = 512;
    private static final int TITLE_HEIGHT = 14;
    private static final int MEASURE_PADDING = 64;      // GTNH MEASURE_PADDING
    private static final long EVICT_AFTER_NS = 10_000_000_000L;
    private static final int TEXT_OPAQUE = 0xFF404040;
    private static final int TEXT_TRANSPARENT = 0xFFFFFFFF;
    private static final Identifier BG = Identifier.parse("notenoughitems:textures/gui/recipebg.png");
    private static final int BG_SRC_W = 176, BG_SRC_H = 166, BG_BORDER = 5, BG_TEX = 256;
    private static final int BG_MARGIN = 4;            // GTNH PanelBackdrop: recipebg.png has a 4 px transparent margin

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>(16, 0.75f, true);
    private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
    private static int counter;
    private static int animationFrames;
    private static long animationNanos;   // CPU time spent redrawing for animation, for the benchmark
    private static long nanosAtLastTick;
    private static final long ANIMATION_BUDGET_NS = 2_000_000; // GTNH PanelFboManager.FRAME_BUDGET_NS
    private static GuiRenderState state;
    private static GuiRenderer renderer;
    private static TextureTarget scratch;
    private static final long QUEUE_BUDGET_NS = 4_000_000; // GTNH draws for 2 ms a frame; this runs once a tick
    private static final int QUEUE_PER_TICK = 4;
    private static Object level;

    private PanelTextures() {}

    private static final class Entry {
        final String key;
        final RecipeSnapshot snapshot;
        final PanelSettings settings;
        TextureTarget target;
        PanelGpu.Picture picture;
        Identifier location;
        /** A readback of the target is on its way. */
        boolean reading;
        String renderedStatus;
        boolean failed;
        /** Over the texture budget: no picture until another panel's is dropped. */
        boolean capacityLimited;
        long bytes;
        boolean animate;
        long animatedAt;
        /** What the drawing paints, {minX, minY, maxX, maxY} from its corner; null until the GPU has answered. */
        int[] area;
        boolean measuring;
        long lastUsed = System.nanoTime();

        Entry(String key, RecipeSnapshot snapshot, PanelSettings settings) {
            this.key = key;
            this.snapshot = snapshot;
            this.settings = settings;
        }
    }

    /** Redraws this picture on the next tick, so its items animate. GTNH does that for panels within 3 blocks. */
    public static void animate(RecipeSnapshot snapshot, PanelSettings settings) {
        Entry e = ENTRIES.get(key(snapshot, settings));
        if (e != null) e.animate = true;
    }

    /** How many times a picture was redrawn for animation; the smoke test reads it. */
    public static int animationFrames() {
        return animationFrames;
    }

    public static long animationNanos() {
        return animationNanos;
    }

    /** True when drawing this panel was tried and failed (too large for a panel, or NEI threw). */
    public static boolean failed(RecipeSnapshot snapshot, PanelSettings settings) {
        Entry e = ENTRIES.get(key(snapshot, settings));
        return e != null && e.failed;
    }

    /** The stack drawn at (u, v) of the picture, both 0 to 1 from its top left; empty while there is no picture. */
    public static ItemStack stackAt(RecipeSnapshot snapshot, PanelSettings settings, float u, float v) {
        Entry e = ENTRIES.get(key(snapshot, settings));
        if (e == null || e.failed || e.location == null || e.area == null) return ItemStack.EMPTY;
        RecipeDrawing drawing = NeiBridge.drawing(e.snapshot);
        if (drawing == null) return ItemStack.EMPTY;
        int[] at = PanelLayout.around(drawing.width(), drawing.height(), e.area);
        return drawing.hoveredStack((int) (u * at[0]) - at[1], (int) (v * at[0]) - at[2]).orElse(ItemStack.EMPTY);
    }

    /** True when this panel has no picture because {@link #MAX_PANELS} others have one. */
    public static boolean full(RecipeSnapshot snapshot, PanelSettings settings) {
        String key = key(snapshot, settings);
        if (!ENTRIES.containsKey(key)) return ENTRIES.size() >= MAX_PANELS;
        Entry e = ENTRIES.get(key);
        if (e.capacityLimited) e.lastUsed = System.nanoTime();
        return e.capacityLimited;
    }

    /** True when a mipmapped picture of {@code px} by {@code px} does not fit GTNH's textureBudgetMB; marks the entry. */
    private static boolean overBudget(Entry e, int px) {
        long bytes = 0;
        for (int size = px; size > 0; size /= 2) bytes += (long) size * size * 4;
        long used = 0;
        for (Entry other : ENTRIES.values()) {
            if (other != e && other.target != null) used += other.bytes;
        }
        e.capacityLimited = used + bytes > PanelConfig.Client.textureBudgetMB * 1024L * 1024L;
        if (!e.capacityLimited) e.bytes = bytes;
        return e.capacityLimited;
    }

    private static String key(RecipeSnapshot snapshot, PanelSettings settings) {
        return snapshot.recipeId() + "#" + Arrays.toString(snapshot.selection()) + "#" + settings.customName
                + "#" + settings.transparent + "#" + PanelConfig.Client.supersample;
    }

    public static Identifier get(RecipeSnapshot snapshot, PanelSettings settings) {
        String key = key(snapshot, settings);
        Entry e = ENTRIES.get(key);
        if (e == null) {
            if (ENTRIES.size() >= MAX_PANELS) return null;
            e = new Entry(key, snapshot, settings);
            ENTRIES.put(key, e);
            QUEUE.add(key);
            return null;
        }
        e.lastUsed = System.nanoTime();
        return e.failed || e.picture == null || !e.picture.filled ? null : e.location;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // GTNH draws every picture again after a world change and a resource reload (pack, language, F3+T)
        if (level != mc.level || PanelClient.reloading(mc)) {
            clear();
            level = mc.level;
            if (PanelClient.reloading(mc)) return;
        }
        long now = System.nanoTime();
        boolean freed = false;
        for (Iterator<Entry> it = ENTRIES.values().iterator(); it.hasNext();) {
            Entry e = it.next();
            if (now - e.lastUsed > EVICT_AFTER_NS) {
                release(e);
                it.remove();
                freed = true;
            }
        }
        if (freed) {
            for (Entry e : ENTRIES.values()) {
                if (e.capacityLimited) QUEUE.add(e.key);
            }
        }
        String key = QUEUE.poll();
        if (key == null) {
            for (Entry e : ENTRIES.values()) {
                if (e.renderedStatus != null && !e.failed) {
                    RecipeDrawing d = NeiBridge.drawing(e.snapshot);
                    if (d != null && !d.status().name().equals(e.renderedStatus)) {
                        e.area = null;
                        key = e.key;
                        break;
                    }
                }
            }
        }
        Entry queued = key == null ? null : ENTRIES.get(key);
        if (queued != null) draw(mc, queued);
        // more of the waiting panels while there is time, as GTNH does
        for (int more = 1; more < QUEUE_PER_TICK && System.nanoTime() - now < QUEUE_BUDGET_NS
                && (key = QUEUE.poll()) != null; more++) {
            Entry next = ENTRIES.get(key);
            if (next != null) draw(mc, next);
        }
        // GTNH re-renders the items of the panels the player stands near, once a tick, and stops at 2 ms of work; the
        // ones left out go first the next time
        List<Entry> near = new ArrayList<>();
        for (Entry e : ENTRIES.values()) {
            if (e.animate && e != queued && !e.failed && e.location != null) near.add(e);
            e.animate = false;
        }
        near.sort(Comparator.comparingLong(e -> e.animatedAt));
        long spent = animationNanos - nanosAtLastTick; // what the last tick's redraws still cost after it
        nanosAtLastTick = animationNanos;
        for (Entry e : near) {
            long start = System.nanoTime();
            e.animatedAt = start;
            animationFrames++;
            draw(mc, e);
            long took = System.nanoTime() - start;
            animationNanos += took;
            spent += took;
            if (spent >= ANIMATION_BUDGET_NS) break;
        }
    }

    private static void draw(Minecraft mc, Entry e) {
        try {
            render(mc, e);
        } catch (RuntimeException | LinkageError | ReflectiveOperationException ex) {
            NEIRecipePanels.LOG.warn("Could not draw recipe panel {}", e.snapshot.recipeId(), ex);
            e.failed = true;
        }
    }

    public static void clear() {
        for (Entry e : ENTRIES.values()) release(e);
        ENTRIES.clear();
        QUEUE.clear();
        level = null; // don't keep a left world in memory
        if (renderer != null) {
            renderer.close();
            renderer = null;
            state = null;
        }
    }

    private static void release(Entry e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.location != null) mc.getTextureManager().release(e.location);
        if (e.picture != null) e.picture.close();
        if (e.target != null) e.target.destroyBuffers();
        e.picture = null;
        e.target = null;
        e.location = null;
    }

    private static void render(Minecraft mc, Entry e) throws ReflectiveOperationException {
        RecipeDrawing drawing = NeiBridge.drawing(e.snapshot);
        if (drawing == null) {
            e.failed = true;
            return;
        }
        RecipeDrawing.Status status = drawing.status();
        e.renderedStatus = status.name();
        if (status == RecipeDrawing.Status.MISSING || status == RecipeDrawing.Status.LOADING) {
            release(e);
            e.renderedStatus = status.name();
            return;
        }

        if (state == null) {
            state = new GuiRenderState();
            renderer = PanelGpu.newRenderer(mc, state);
        }
        // GTNH also measures what the handler paints outside its box (PanelFboManager.measureDrawnArea)
        if (e.area == null) {
            if (!e.measuring) measure(mc, e, drawing);
            return;
        }
        int[] at = PanelLayout.around(drawing.width(), drawing.height(), e.area);
        int side = at[0], ox = at[1], oy = at[2];
        if (side > MAX_SIDE) {
            e.failed = true;
            return;
        }
        int ss = Math.max(1, PanelConfig.Client.supersample);
        int px = side * ss;

        if (e.reading) return;
        if (e.target != null && e.target.width != px) release(e);
        if (e.target == null) {
            if (overBudget(e, px)) return;
            e.target = PanelGpu.newTarget(px);
            e.location = NEIRecipePanels.id("dynamic/panel_" + (counter++));
            e.picture = new PanelGpu.Picture(px);
            PanelGpu.register(e.location, e.picture);
        }
        RenderTarget target = e.target;
        PanelGpu.clear(target);

        GuiGraphicsExtractor g = new GuiGraphicsExtractor(mc, state, side, side);
        Font font = mc.font;
        if (!e.settings.transparent) drawBackdrop(g, side);
        String title = e.settings.customName.isEmpty() ? drawing.title() : e.settings.customName;
        if (title != null && !title.isEmpty()) {
            String trimmed = font.plainSubstrByWidth(title, side - 16);
            g.text(font, trimmed, (side - font.width(trimmed)) / 2, 5,
                    e.settings.transparent ? TEXT_TRANSPARENT : TEXT_OPAQUE, false);
        }
        drawing.draw(g, ox, oy, 0);

        PanelGpu.draw(mc, renderer, target, px, ss);
        PanelGpu.Picture picture = e.picture;
        e.reading = true;
        PanelGpu.read(target, px, pixels -> {
            e.reading = false;
            long start = System.nanoTime();
            if (e.picture == picture) picture.upload(pixels); // not released meanwhile
            animationNanos += System.nanoTime() - start;
        });
    }

    /** Draws the recipe alone and reads it back; the answer comes a frame or so later and queues the panel again. */
    private static void measure(Minecraft mc, Entry e, RecipeDrawing drawing) throws ReflectiveOperationException {
        e.measuring = true;
        if (scratch == null) scratch = PanelGpu.newTarget(MAX_SIDE);
        PanelGpu.clear(scratch);
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(mc, state, MAX_SIDE, MAX_SIDE);
        drawing.draw(g, MEASURE_PADDING, MEASURE_PADDING, 0);
        PanelGpu.draw(mc, renderer, scratch, MAX_SIDE, 1);
        int width = drawing.width(), height = drawing.height();
        PanelGpu.read(scratch, MAX_SIDE, pixels -> {
            e.area = paintedArea(pixels, width, height);
            e.measuring = false;
            QUEUE.add(e.key);
        });
    }

    /** The bounds of everything painted, or NEI's box when nothing is. The rows of a readback run bottom up. */
    private static int[] paintedArea(java.nio.ByteBuffer rgba, int width, int height) {
        int minX = MAX_SIDE, minY = MAX_SIDE, maxX = 0, maxY = 0;
        for (int row = 0; row < MAX_SIDE; row++) {
            for (int x = 0; x < MAX_SIDE; x++) {
                if (rgba.get((row * MAX_SIDE + x) * 4 + 3) == 0) continue;
                int y = MAX_SIDE - 1 - row;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x + 1);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y + 1);
            }
        }
        if (maxX <= minX) return new int[] { 0, 0, width, height };
        return new int[] { minX - MEASURE_PADDING, minY - MEASURE_PADDING,
                maxX - MEASURE_PADDING, maxY - MEASURE_PADDING };
    }

    private static void drawBackdrop(GuiGraphicsExtractor g, int side) {
        int b = Math.min(BG_BORDER, side / 2);
        int[] dx = { 0, b, side - b, side };
        int[] sx = { BG_MARGIN, BG_MARGIN + BG_BORDER, BG_MARGIN + BG_SRC_W - BG_BORDER, BG_MARGIN + BG_SRC_W };
        int[] sy = { BG_MARGIN, BG_MARGIN + BG_BORDER, BG_MARGIN + BG_SRC_H - BG_BORDER, BG_MARGIN + BG_SRC_H };
        for (int ix = 0; ix < 3; ix++) {
            for (int iy = 0; iy < 3; iy++) {
                PanelGpu.blit(g, BG, dx[ix], dx[iy], sx[ix], sy[iy], dx[ix + 1] - dx[ix],
                        dx[iy + 1] - dx[iy], sx[ix + 1] - sx[ix], sy[iy + 1] - sy[iy], BG_TEX, BG_TEX);
            }
        }
    }
//#else
public final class PanelTextures {
    private PanelTextures() {}

    /** 26.x: not drawn through NEI yet, the renderer keeps its own layout. */
    public static net.minecraft.resources.Identifier get(gtnhqol.neirecipepanels.recipe.RecipeSnapshot snapshot,
            gtnhqol.neirecipepanels.config.PanelSettings settings) {
        return null;
    }

    public static void tick() {}

    public static boolean failed(gtnhqol.neirecipepanels.recipe.RecipeSnapshot snapshot,
            gtnhqol.neirecipepanels.config.PanelSettings settings) {
        return false;
    }

    public static void animate(gtnhqol.neirecipepanels.recipe.RecipeSnapshot snapshot,
            gtnhqol.neirecipepanels.config.PanelSettings settings) {}

    public static int animationFrames() {
        return 0;
    }

    public static long animationNanos() {
        return 0;
    }

    public static net.minecraft.world.item.ItemStack stackAt(gtnhqol.neirecipepanels.recipe.RecipeSnapshot snapshot,
            gtnhqol.neirecipepanels.config.PanelSettings settings, float u, float v) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    public static void clear() {}
//#endif
}
