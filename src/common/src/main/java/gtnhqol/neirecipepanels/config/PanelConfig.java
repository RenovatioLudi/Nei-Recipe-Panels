package gtnhqol.neirecipepanels.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;

/**
 * Config in {@code config/neirecipepanels.properties}, mirroring GTNH {@code PanelConfig}.
 */
public final class PanelConfig {

    public static final String FILE_NAME = "neirecipepanels.properties";

    private PanelConfig() {}

    public enum PanelMode {
        DISABLED,
        CREATIVE_ONLY,
        OP_ONLY,
        EVERYONE;

        public static PanelMode fromOrdinal(int ordinal) {
            PanelMode[] values = values();
            return ordinal >= 0 && ordinal < values.length ? values[ordinal] : EVERYONE;
        }

        public static PanelMode parse(String value, PanelMode fallback) {
            if (value == null) return fallback;
            try {
                return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return fallback;
            }
        }
    }

    public static final class Recipe {
        public static boolean registerBlueprintRecipe = true;
    }

    public static final class Server {
        public static PanelMode panelMode = PanelMode.EVERYONE;
        public static boolean consumeInCreative = false;
        public static int maxIngredients = RecipeSnapshot.MAX_SLOTS;
        public static int maxSnapshotBytes = 16384;
    }

    public static final class Client {
        public static int textureBudgetMB = 128;
        public static int supersample = 2;
        public static boolean buttonRequiresBlueprint = true;
    }

    /** Server-synced values used by the client UI; reset to local config when leaving a world. */
    public static final class Synced {
        public static PanelMode panelMode = Server.panelMode;
        public static boolean consumeInCreative = Server.consumeInCreative;

        public static void apply(PanelMode mode, boolean consumeCreative) {
            panelMode = mode == null ? PanelMode.EVERYONE : mode;
            consumeInCreative = consumeCreative;
        }

        public static void reset() {
            panelMode = Server.panelMode;
            consumeInCreative = Server.consumeInCreative;
        }
    }

    public static void load(Path configDir) {
        if (configDir == null) return;
        Path file = configDir.resolve(FILE_NAME);
        Properties props = new Properties();
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                NEIRecipePanels.LOG.warn("Could not read {}", file, e);
            }
        }

        Recipe.registerBlueprintRecipe = readBool(props, "recipe.registerBlueprintRecipe", true);
        Server.panelMode = PanelMode.parse(props.getProperty("server.panelMode"), PanelMode.EVERYONE);
        Server.consumeInCreative = readBool(props, "server.consumeInCreative", false);
        Server.maxIngredients = clamp(readInt(props, "server.maxIngredients", RecipeSnapshot.MAX_SLOTS), 1, RecipeSnapshot.MAX_SLOTS);
        Server.maxSnapshotBytes = clamp(readInt(props, "server.maxSnapshotBytes", 16384), 512, 262144);
        Client.textureBudgetMB = clamp(readInt(props, "client.textureBudgetMB", 128), 32, 4096);
        Client.supersample = clamp(readInt(props, "client.supersample", 2), 1, 4);
        Client.buttonRequiresBlueprint = readBool(props, "client.buttonRequiresBlueprint", true);

        Synced.reset();

        if (!Files.isRegularFile(file)) {
            save(configDir);
        }
    }

    public static void save(Path configDir) {
        if (configDir == null) return;
        Path file = configDir.resolve(FILE_NAME);
        Properties props = new Properties();
        props.setProperty("recipe.registerBlueprintRecipe", Boolean.toString(Recipe.registerBlueprintRecipe));
        props.setProperty("server.panelMode", Server.panelMode.name());
        props.setProperty("server.consumeInCreative", Boolean.toString(Server.consumeInCreative));
        props.setProperty("server.maxIngredients", Integer.toString(Server.maxIngredients));
        props.setProperty("server.maxSnapshotBytes", Integer.toString(Server.maxSnapshotBytes));
        props.setProperty("client.textureBudgetMB", Integer.toString(Client.textureBudgetMB));
        props.setProperty("client.supersample", Integer.toString(Client.supersample));
        props.setProperty("client.buttonRequiresBlueprint", Boolean.toString(Client.buttonRequiresBlueprint));
        try {
            Files.createDirectories(configDir);
            try (OutputStream out = Files.newOutputStream(file)) {
                props.store(out, "NEI Recipe Panels configuration");
            }
        } catch (IOException e) {
            NEIRecipePanels.LOG.warn("Could not write {}", file, e);
        }
    }

    private static boolean readBool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    private static int readInt(Properties p, String key, int def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
