package gtnhqol.neirecipepanels.smoketest;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.client.PanelTextures;
import gtnhqol.neirecipepanels.client.RecipePanelConfigScreen;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.config.PanelSettings;
import gtnhqol.neirecipepanels.item.RecipePanelItem;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * NEI Recipe Panels' test driver. Never part of the mod's jar: each loader builds it with a small entry class into its own
 * jar ({@code tools/build.sh <mc> --driver}).
 *
 * <p>Runs the commands of {@code <game dir>/neirecipepanels-smoketest/script.txt} one per tick and writes {@code PASS} /
 * {@code FAIL} lines to {@code neirecipepanels-smoketest/out.log}. Mouse positions are GUI-scaled.
 */
public final class NeiRecipePanelsSmoke {

    private static final Logger LOG = LoggerFactory.getLogger("NEIRECIPEPANELS-SMOKE");
    private static final String WORLD = "neirecipepanelstest";
    private static final int SCAN = 8;

    private final Deque<String> queue = new ArrayDeque<>();
    private final Path dir = Path.of("neirecipepanels-smoketest").toAbsolutePath();
    private final Path out = dir.resolve("out.log");
    private int waitTicks, menuTicks, errors, passes, fails;
    private boolean started, waitingForWorld, skipping;
    private String section = "";
    private double lastX = -1, lastY = -1;
    /** A step that runs once per tick until it returns true (the script waits for it). */
    private BooleanSupplier busy;
    private volatile boolean shotPending;
    private final Map<String, int[]> shots = new HashMap<>();

    public NeiRecipePanelsSmoke() {
        try {
            Files.createDirectories(dir.resolve("shots"));
            Files.writeString(out, "");
            Path script = dir.resolve("script.txt");
            if (Files.exists(script)) queue.addAll(Files.readAllLines(script));
        } catch (IOException e) {
            throw new RuntimeException("NEI Recipe Panels smoke test: cannot set up " + dir, e);
        }
        report("driver loaded");
    }

    private static Screen screen(Minecraft mc) {
        return SmokeVersion.screen(mc);
    }

    /** Call at the end of every client tick. */
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (!SmokeVersion.menuUp(mc)) {
                menuTicks = 0;
                return;
            }
            if (++menuTicks < 40) return;
            started = true;
            report("READY title screen");
        }
        if (waitingForWorld) {
            if (mc.player == null || mc.level == null || screen(mc) != null) return;
            waitingForWorld = false;
            waitTicks = 60;
            report("IN_WORLD " + WORLD);
            return;
        }
        if (shotPending) return;
        if (busy != null) {
            try {
                if (busy.getAsBoolean()) busy = null;
            } catch (Throwable t) {
                busy = null;
                error("busy step", t);
            }
            return;
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        while (!queue.isEmpty()) {
            String line = queue.poll().strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (skipping && !line.startsWith("section") && !line.startsWith("quit")) continue;
            try {
                run(mc, line);
            } catch (Throwable t) {
                error("'" + line + "'", t);
            }
            break;
        }
    }

    private void error(String where, Throwable t) {
        errors++;
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        report("ERROR in " + where + ": " + sw);
    }

    private void run(Minecraft mc, String line) throws Exception {
        String[] a = line.split("\\s+");
        Window w = mc.getWindow();
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "section" -> {
                skipping = false;
                section = line.substring(7).strip();
                report("== " + section);
            }
            case "needsnei" -> { // needsnei: skip the rest of this section when NEI Rewrite is not the loaded recipe viewer
                if (!nei()) {
                    skipping = true;
                    report("SKIP " + section + ": notenoughitems is not loaded (PROVIDER=nei runs it)");
                }
            }
            case "world" -> {
                SmokeVersion.openWorld(mc, WORLD);
                waitingForWorld = true;
                report("opening world " + WORLD);
            }
            case "wait" -> waitTicks = Integer.parseInt(a[1]);
            case "cmd" -> {
                String c = line.substring(line.indexOf(' ') + 1);
                mc.player.connection.sendCommand(c.startsWith("/") ? c.substring(1) : c);
                waitTicks = 4;
            }
            case "inv" -> {
                SmokeVersion.setScreen(mc, new InventoryScreen(mc.player));
                waitTicks = 15;
                report("opened inventory");
            }
            case "close" -> {
                if (screen(mc) != null) screen(mc).onClose();
                waitTicks = 8;
            }
            case "guiscale" -> {
                mc.options.guiScale().set(Integer.parseInt(a[1]));
                SmokeVersion.resizeGui(mc);
                waitTicks = 20;
                report("gui scale " + w.getGuiScale() + " (" + w.getGuiScaledWidth() + "x" + w.getGuiScaledHeight() + ")");
            }
            case "move" -> moveMouse(mc, Double.parseDouble(a[1]), Double.parseDouble(a[2])); // move <gui x> <gui y>
            case "key" -> {
                if (lastX >= 0) moveMouse(mc, lastX, lastY);
                SmokeVersion.pressKey(mc, SmokeVersion.keyCode(a[1]));
                waitTicks = 2;
                report("pressed " + a[1]);
            }
            case "shot" -> { // shot <name>: a screenshot of the frame, saved as shots/<name>.png
                if (lastX >= 0) moveMouse(mc, lastX, lastY);
                shot(mc, a[1]);
            }
            case "shotdiff" -> { // shotdiff <a> <b> <min>: the two shots differ in at least <min> pixels
                int[] x = shots.get(a[1]), y = shots.get(a[2]);
                int min = Integer.parseInt(a[3]);
                if (x == null || y == null || x.length != y.length) {
                    check("shots " + a[1] + " and " + a[2] + " differ in >= " + min + " pixels", false, "missing or different size");
                } else {
                    int n = 0;
                    for (int i = 0; i < x.length; i++) if (x[i] != y[i]) n++;
                    check("shots " + a[1] + " and " + a[2] + " differ in >= " + min + " pixels", n >= min, String.valueOf(n));
                }
            }
            case "expect" -> { // expect <probe> <value>
                String got = probe(mc, a[1]);
                check(a[1] + " == " + a[2], got.equals(a[2]), got);
            }
            case "expectmin" -> {
                String got = probe(mc, a[1]);
                check(a[1] + " >= " + a[2], Integer.parseInt(got) >= Integer.parseInt(a[2]), got);
            }
            case "expectcontains" -> { // expectcontains <probe> <text>
                String got = probe(mc, a[1]);
                String want = line.substring(line.indexOf(a[1]) + a[1].length()).strip();
                check(a[1] + " contains '" + want + "'", got.contains(want), got);
            }
            case "print" -> report("PROBE " + a[1] + " = " + probe(mc, a[1]));
            case "giveblueprint" -> { // giveblueprint [n]
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 1;
                mc.player.connection.sendCommand("give @s " + NEIRecipePanels.MODID + ":recipe_blueprint " + n);
                waitTicks = 8;
            }
            case "tooltip" -> tooltip(mc, a, line); // tooltip <inventory slot> contains <text>
            case "openrecipes" -> openRecipes(mc, a[1]); // openrecipes <item id>
            case "imprint" -> imprint(mc, a.length > 1 && a[1].equals("refuse"));
            case "placepanel" -> placePanel(mc, a); // placepanel dx dy dz <dir> [refuse]
            case "breakpanel" -> breakPanel(mc, a); // breakpanel dx dy dz
            case "select" -> { // select <hotbar slot 0-8>
                SmokeVersion.select(mc.player, Integer.parseInt(a[1]));
                waitTicks = 4;
            }
            case "lookat" -> {
                BlockPos p = mc.player.blockPosition().offset(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
                mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(p));
                waitTicks = 5;
            }
            case "config" -> config(a[1], a[2]); // config <field> <value> (PanelConfig: panelMode, server.consumeInCreative, ...)
            case "openconfig" -> openConfig(mc);
            case "setname" -> { // setname <text>: types into the open config screen's name box
                EditBox box = (EditBox) screenField("nameField");
                box.setValue(line.substring(line.indexOf(' ') + 1).strip());
                waitTicks = 3;
                report("name typed: " + box.getValue());
            }
            case "toggletransparent" -> { // clicks the config screen's background button
                Button b = (Button) screenField("transparentButton");
                pressButton(b);
                waitTicks = 3;
                report("background button now reads: " + b.getMessage().getString());
            }
            case "quit" -> {
                report("QUIT errors=" + errors + " passes=" + passes + " fails=" + fails);
                mc.stop();
            }
            default -> {
                errors++;
                report("ERROR unknown command '" + line + "'");
            }
        }
    }

    private static boolean nei() {
        return NEIRecipePanels.client.isNeiLoaded();
    }

    // ---- the mod's commands ----

    private void tooltip(Minecraft mc, String[] a, String line) {
        int slot = Integer.parseInt(a[1]);
        if (!a[2].equals("contains")) throw new IllegalArgumentException("tooltip <slot> contains <text>");
        String want = line.substring(line.indexOf("contains") + 8).strip();
        ItemStack stack = mc.player.getInventory().getItem(slot);
        if (stack.isEmpty()) {
            check("tooltip of slot " + slot + " contains '" + want + "'", false, "the slot is empty");
            return;
        }
        List<Component> lines = SmokeVersion.tooltip(mc, stack);
        StringBuilder all = new StringBuilder();
        boolean found = false;
        for (Component c : lines) {
            all.append(c.getString()).append(" | ");
            if (c.getString().contains(want)) found = true;
        }
        check("tooltip of slot " + slot + " contains '" + want + "'", found, all.toString());
    }

    private void openRecipes(Minecraft mc, String id) {
        if (!nei()) {
            report("SKIP " + section + ": openrecipes needs NEI Rewrite (notenoughitems is not loaded)");
            return;
        }
        Item item = SmokeVersion.item(id);
        if (item == null || new ItemStack(item).isEmpty()) {
            check("openrecipes " + id + ": the item exists", false, "no such item");
            return;
        }
        boolean opened = SmokeNei.openRecipes(new ItemStack(item));
        check("NEI opens its recipes for " + id, opened, "API.openRecipes returned false");
        waitTicks = 20;
    }

    /**
     * Takes the first recipe NEI shows, builds the snapshot like the Panel button and sends it the way the button does.
     * With {@code refuse} the server must not hand out a panel.
     */
    private void imprint(Minecraft mc, boolean refuse) {
        if (!nei()) {
            report("SKIP " + section + ": imprint needs NEI Rewrite (notenoughitems is not loaded)");
            return;
        }
        int before = panelItems(mc.player);
        int[] phase = {0, 0};
        busy = () -> {
            phase[1]++;
            if (phase[0] == 0) { // wait until NEI has recipes to show
                if (SmokeNei.visibleRecipes() > 0) {
                    CompoundTag snapshot = SmokeNei.captureFirst();
                    check("NeiBridge.capture builds a snapshot of the first visible recipe", snapshot != null, "null");
                    if (snapshot == null) return true;
                    NEIRecipePanels.client.sendMakePanel(snapshot);
                    phase[0] = 1;
                    phase[1] = 0;
                } else if (phase[1] > 200) {
                    check("NEI shows recipes to imprint", false, "no visible recipes after 200 ticks");
                    return true;
                }
                return false;
            }
            if (refuse) {
                if (phase[1] < 40) return false;
                int now = panelItems(mc.player);
                check("the server refuses the imprint (no panel item arrives)", now == before, "panel items " + before + " -> " + now);
                return true;
            }
            int now = panelItems(mc.player);
            if (now > before) {
                check("the imprinted panel arrives in the inventory", true, "panel items " + before + " -> " + now);
                waitTicks = 5;
                return true;
            }
            if (phase[1] > 100) {
                check("the imprinted panel arrives in the inventory", false, "panel items still " + now + " after 100 ticks");
                return true;
            }
            return false;
        };
    }

    private int hotbarSlotOfPanel(Player p, boolean imprinted) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(NEIRecipePanels.recipePanelItem) && (RecipePanelItem.getSnapshot(s) != null) == imprinted) return i;
        }
        return -1;
    }

    /** Right-clicks the face of the block at the offset with a held panel; a blank one ({@code refuse}) must not place. */
    private void placePanel(Minecraft mc, String[] a) {
        BlockPos clicked = mc.player.blockPosition().offset(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
        Direction face = Direction.byName(a[4].toLowerCase(Locale.ROOT));
        boolean refuse = a.length > 5 && a[5].equals("refuse");
        BlockPos target = clicked.relative(face);
        String what = (refuse ? "blank panel" : "panel") + " at " + target.toShortString() + " facing " + face.getName();
        int slot = hotbarSlotOfPanel(mc.player, !refuse);
        if (slot < 0) {
            check("a " + (refuse ? "blank" : "imprinted") + " panel is in the hotbar to place", false, "none");
            return;
        }
        SmokeVersion.select(mc.player, slot);
        ItemStack held = mc.player.getInventory().getItem(slot).copy();
        int[] phase = {0, 0};
        busy = () -> {
            phase[1]++;
            if (phase[0] == 0) {
                if (phase[1] < 3) return false; // let the selected slot reach the server
                Vec3 hit = Vec3.atCenterOf(clicked).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
                var result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, clicked, false));
                report("right-clicked " + clicked.toShortString() + " " + face.getName() + ": " + result);
                phase[0] = 1;
                phase[1] = 0;
                return false;
            }
            if (phase[1] < 15) return false;
            BlockState st = mc.level.getBlockState(target);
            boolean panel = st.is(NEIRecipePanels.recipePanelBlock);
            if (refuse) {
                check(what + " is not placed", !panel, st.toString());
                return true;
            }
            boolean ok = panel && st.getValue(RecipePanelBlock.FACING) == face;
            BlockEntity be = mc.level.getBlockEntity(target);
            boolean data = be instanceof RecipePanelBlockEntity p && p.hasSnapshot();
            check(what + " is placed by right-click with its recipe data", ok && data, st + (data ? "" : ", no recipe data"));
            if (!ok || !data) placeDirect(mc, target, face, held);
            return true;
        };
    }

    /** Fallback when right-click placing failed (already reported): put the panel there on the server, so later steps can run. */
    private void placeDirect(Minecraft mc, BlockPos target, Direction face, ItemStack held) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;
        CompoundTag snapshot = RecipePanelItem.getSnapshot(held);
        CompoundTag settings = RecipePanelItem.getSettings(held);
        server.execute(() -> {
            ServerLevel level = server.overworld();
            level.setBlock(target, NEIRecipePanels.recipePanelBlock.defaultBlockState().setValue(RecipePanelBlock.FACING, face), 3);
            if (level.getBlockEntity(target) instanceof RecipePanelBlockEntity be) be.setData(snapshot, settings);
        });
        report("fallback: set the panel block at " + target.toShortString() + " on the server");
        waitTicks = 10;
    }

    /** Breaks the block at the offset like a player: creative at once, survival by mining it. */
    private void breakPanel(Minecraft mc, String[] a) {
        BlockPos p = mc.player.blockPosition().offset(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
        BlockState st = mc.level.getBlockState(p);
        if (!st.is(NEIRecipePanels.recipePanelBlock)) {
            check("a panel is at " + p.toShortString() + " to break", false, st.toString());
            return;
        }
        Direction face = st.getValue(RecipePanelBlock.FACING);
        int[] n = {0};
        busy = () -> {
            if (n[0]++ == 0) mc.gameMode.startDestroyBlock(p, face);
            else mc.gameMode.continueDestroyBlock(p, face);
            if (mc.level.getBlockState(p).isAir()) {
                report("panel at " + p.toShortString() + " broken after " + n[0] + " ticks");
                waitTicks = 6;
                return true;
            }
            if (n[0] > 300) {
                check("the panel at " + p.toShortString() + " breaks", false, "still there after 300 ticks");
                return true;
            }
            return false;
        };
    }

    private void config(String name, String value) throws ReflectiveOperationException {
        Class<?>[] holders = {PanelConfig.Server.class, PanelConfig.Client.class, PanelConfig.Recipe.class};
        String field = name;
        int dot = name.indexOf('.');
        if (dot > 0) {
            String h = name.substring(0, dot).toLowerCase(Locale.ROOT);
            field = name.substring(dot + 1);
            holders = new Class<?>[] {switch (h) {
                case "server" -> PanelConfig.Server.class;
                case "client" -> PanelConfig.Client.class;
                case "recipe" -> PanelConfig.Recipe.class;
                default -> throw new IllegalArgumentException("unknown config group " + h);
            }};
        }
        for (Class<?> c : holders) {
            Field f;
            try {
                f = c.getField(field);
            } catch (NoSuchFieldException e) {
                continue;
            }
            if (f.getType() == boolean.class) f.setBoolean(null, Boolean.parseBoolean(value));
            else if (f.getType() == int.class) f.setInt(null, Integer.parseInt(value));
            else if (f.getType() == PanelConfig.PanelMode.class) f.set(null, PanelConfig.PanelMode.valueOf(value.toUpperCase(Locale.ROOT)));
            else throw new IllegalArgumentException("config field type " + f.getType());
            if (c == PanelConfig.Server.class) { // what the server would sync to the client
                PanelConfig.Synced.apply(PanelConfig.Server.panelMode, PanelConfig.Server.consumeInCreative);
            }
            report("config " + c.getSimpleName().toLowerCase(Locale.ROOT) + "." + field + "=" + value);
            return;
        }
        throw new IllegalArgumentException("no PanelConfig field " + name);
    }

    /** Sneak-right-clicks the nearest hung panel with an empty hand: that opens the config screen. */
    private void openConfig(Minecraft mc) {
        BlockPos p = nearestPanel(mc);
        if (p == null) {
            check("a hung panel is near to open its config screen", false, "none within " + SCAN + " blocks");
            return;
        }
        if (!mc.player.getInventory().getItem(SmokeVersion.selected(mc.player)).isEmpty()) {
            check("the hand is empty for the sneak-click (a held item takes the click)", false, "clear the inventory first");
            return;
        }
        Direction face = mc.level.getBlockState(p).getValue(RecipePanelBlock.FACING);
        int[] n = {0};
        busy = () -> {
            if (n[0]++ == 0) {
                mc.options.keyShift.setDown(true);
                return false;
            }
            if (n[0] < 5) return false;
            boolean sneaking = mc.player.isShiftKeyDown();
            if (sneaking) mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(p), face, p, false));
            mc.options.keyShift.setDown(false);
            check("the player is sneaking for the click", sneaking, "isShiftKeyDown false");
            waitTicks = 10;
            return true;
        };
    }

    private static void pressButton(Button b) throws ReflectiveOperationException {
        //#if <=1.21.1
        b.onPress();
        if (true) return;
        //#endif
        for (Class<?> c = b.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals("onPress") || m.getParameterCount() > 1) continue;
                m.setAccessible(true);
                m.invoke(b, m.getParameterCount() == 0 ? new Object[0] : new Object[] {null});
                return;
            }
        }
        throw new NoSuchMethodException("Button.onPress");
    }

    private Object screenField(String name) throws ReflectiveOperationException {
        Minecraft mc = Minecraft.getInstance();
        if (!(screen(mc) instanceof RecipePanelConfigScreen s)) {
            throw new IllegalStateException("the config screen is not open (screen is " + screenName(screen(mc)) + ")");
        }
        Field f = RecipePanelConfigScreen.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(s);
    }

    // ---- probes ----

    private String probe(Minecraft mc, String name) {
        return switch (name) {
            case "panelitems" -> String.valueOf(panelItems(mc.player));
            case "blankpanels" -> String.valueOf(countItems(mc.player, NEIRecipePanels.recipePanelItem, false));
            case "blueprints" -> String.valueOf(countItems(mc.player, NEIRecipePanels.recipeBlueprintItem, null));
            case "panelanywhere" -> String.valueOf(panelItems(mc.player) + droppedPanels(mc));
            case "dropped" -> String.valueOf(droppedPanels(mc));
            case "panelblocks" -> String.valueOf(panelBlocks(mc));
            case "status" -> {
                RecipePanelBlockEntity be = nearestEntity(mc);
                RecipeSnapshot s = be == null || !be.hasSnapshot() ? null : RecipeSnapshot.read(be.getSnapshot());
                if (s == null) yield "none";
                String key = NEIRecipePanels.client.statusKey(s);
                yield key.isEmpty() ? "ready" : key;
            }
            case "texture" -> {
                RecipePanelBlockEntity be = nearestEntity(mc);
                RecipeSnapshot s = be == null || !be.hasSnapshot() ? null : RecipeSnapshot.read(be.getSnapshot());
                yield String.valueOf(s != null && nei() && PanelTextures.get(s, be.settings()) != null);
            }
            case "panelname" -> {
                RecipePanelBlockEntity be = nearestEntity(mc);
                yield be == null ? "none" : be.settings().customName;
            }
            case "paneltransparent" -> {
                RecipePanelBlockEntity be = nearestEntity(mc);
                yield be == null ? "none" : String.valueOf(be.settings().transparent);
            }
            case "nei" -> String.valueOf(nei());
            case "screen" -> screenName(screen(mc));
            default -> throw new IllegalArgumentException("unknown probe " + name);
        };
    }

    private static String screenName(Screen s) {
        if (s == null) return "none";
        if (s instanceof InventoryScreen) return "InventoryScreen";
        return s.getClass().getSimpleName();
    }

    /** Imprinted panel items in the inventory and on the cursor. */
    private static int panelItems(Player p) {
        return countItems(p, NEIRecipePanels.recipePanelItem, true);
    }

    /** Count of the item in inventory and on the cursor; imprinted: true = only with a recipe, false = only blank, null = all. */
    private static int countItems(Player p, Item item, Boolean imprinted) {
        int n = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) n += countOf(inv.getItem(i), item, imprinted);
        return n + countOf(p.containerMenu.getCarried(), item, imprinted);
    }

    private static int countOf(ItemStack s, Item item, Boolean imprinted) {
        if (s.isEmpty() || !s.is(item)) return 0;
        if (imprinted != null && (RecipePanelItem.getSnapshot(s) != null) != imprinted) return 0;
        return s.getCount();
    }

    private static int droppedPanels(Minecraft mc) {
        int n = 0;
        for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, mc.player.getBoundingBox().inflate(SCAN))) {
            if (e.getItem().is(NEIRecipePanels.recipePanelItem) && RecipePanelItem.getSnapshot(e.getItem()) != null) {
                n += e.getItem().getCount();
            }
        }
        return n;
    }

    private static int panelBlocks(Minecraft mc) {
        int n = 0;
        BlockPos c = mc.player.blockPosition();
        for (int x = -SCAN; x <= SCAN; x++) {
            for (int y = -SCAN; y <= SCAN; y++) {
                for (int z = -SCAN; z <= SCAN; z++) {
                    if (mc.level.getBlockEntity(c.offset(x, y, z)) instanceof RecipePanelBlockEntity) n++;
                }
            }
        }
        return n;
    }

    /** The hung panel the player looks at most directly (the "nearest" panel of the probes), or null. */
    private static BlockPos nearestPanel(Minecraft mc) {
        BlockPos c = mc.player.blockPosition(), best = null;
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
        double bestScore = -2;
        for (int x = -SCAN; x <= SCAN; x++) {
            for (int y = -SCAN; y <= SCAN; y++) {
                for (int z = -SCAN; z <= SCAN; z++) {
                    BlockPos p = c.offset(x, y, z);
                    if (!mc.level.getBlockState(p).is(NEIRecipePanels.recipePanelBlock)) continue;
                    double score = look.dot(Vec3.atCenterOf(p).subtract(eye).normalize());
                    if (score > bestScore) {
                        best = p;
                        bestScore = score;
                    }
                }
            }
        }
        return best;
    }

    private static RecipePanelBlockEntity nearestEntity(Minecraft mc) {
        BlockPos p = nearestPanel(mc);
        return p != null && mc.level.getBlockEntity(p) instanceof RecipePanelBlockEntity be ? be : null;
    }

    // ---- mouse and screenshots ----

    private boolean moveMouse(Minecraft mc, double gx, double gy) throws ReflectiveOperationException {
        Window w = mc.getWindow();
        lastX = gx;
        lastY = gy;
        double rx = gx * w.getScreenWidth() / w.getGuiScaledWidth();
        double ry = gy * w.getScreenHeight() / w.getGuiScaledHeight();
        SmokeVersion.move(mc, rx, ry);
        return SmokeVersion.mouseAt(mc, rx);
    }

    private void shot(Minecraft mc, String name) {
        Path file = dir.resolve("shots").resolve(name + ".png");
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
        }
        shotPending = true;
        SmokeVersion.screenshot(mc, image -> {
            try (image) {
                image.writeToFile(file);
                int[] px = pixels(image);
                shots.put(name, px);
                Set<Integer> colors = new HashSet<>();
                for (int p : px) {
                    colors.add(p);
                    if (colors.size() > 64) break;
                }
                check("shot " + name + " is not a flat picture (>= 16 colours)", colors.size() >= 16, colors.size() + " colours");
                report("SHOT " + name + " " + image.getWidth() + "x" + image.getHeight() + " gui=" + mc.getWindow().getGuiScale());
            } catch (IOException e) {
                errors++;
                report("ERROR screenshot " + file + ": " + e);
            } finally {
                shotPending = false;
                waitTicks = 8;
            }
        });
    }

    private static int[] pixels(NativeImage image) {
        int[] px = new int[image.getWidth() * image.getHeight()];
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) px[y * image.getWidth() + x] = SmokeVersion.argb(image, x, y);
        }
        return px;
    }

    // ---- plumbing ----

    private void check(String what, boolean ok, String got) {
        if (ok) passes++;
        else fails++;
        report((ok ? "PASS " : "FAIL ") + section + ": " + what + (ok ? "" : "  -> got: " + got)
                + (ok && got != null && !got.isEmpty() ? "  (" + got + ")" : ""));
    }

    private synchronized void report(String msg) {
        LOG.info("[NEIRECIPEPANELS-SMOKE] {}", msg);
        try {
            Files.writeString(out, msg + "\n", StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }
}
