package gtnhqol.neirecipepanels;

import java.nio.file.Path;
import java.util.function.BiConsumer;

import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.item.RecipeBlueprintItem;
import gtnhqol.neirecipepanels.item.RecipePanelItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Shared mod constants, registry handles, and sided hooks for NEI Recipe Panels. */
public final class NEIRecipePanels {

    public static final String MODID = "neirecipepanels";
    public static final String NAME = "NEI Recipe Panels";
    public static final Logger LOG = LoggerFactory.getLogger(MODID);

    public static Path configDir;

    public static RecipePanelBlock recipePanelBlock;
    public static BlockEntityType<RecipePanelBlockEntity> recipePanelBlockEntity;
    public static RecipeBlueprintItem recipeBlueprintItem;
    public static RecipePanelItem recipePanelItem;

    /** Server -> player packet sender, wired by the active loader entrypoint. */
    public static BiConsumer<ServerPlayer, Object> toPlayer = (player, packet) -> {};

    /**
     * True while (Neo)Forge puts a block back after another mod cancelled its placement; the player keeps the item then.
     * Set by those loaders' entry points.
     */
    public static java.util.function.Predicate<net.minecraft.world.level.Level> restoringBlocks = level -> false;

    /** Client hooks; remains the no-op implementation on dedicated servers. */
    public static ClientHooks client = new ClientHooks() {};

    private NEIRecipePanels() {}

    //#if >=26.1.2
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
    //#elif >=1.21.1
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
    //#else
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
    //#endif

    public interface ClientHooks {

        default void openPanelRecipe(CompoundTag snapshot, boolean usage) {}

        default void openPanelConfig(BlockPos pos) {}

        default void sendMakePanel(CompoundTag snapshot) {}

        default void sendConfigurePanel(BlockPos pos, String name, boolean transparent) {}

        /** NEI's status of the saved recipe as a lang key; "" when it is fine or NEI is absent. */
        default String statusKey(gtnhqol.neirecipepanels.recipe.RecipeSnapshot snapshot) {
            return "";
        }

        default boolean isNeiLoaded() {
            return false;
        }
    }
}
