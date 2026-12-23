package gtnhqol.neirecipepanels.forge;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.item.RecipeBlueprintItem;
import gtnhqol.neirecipepanels.item.RecipePanelItem;
import gtnhqol.neirecipepanels.network.PanelServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/** Forge 1.20.1 entry point on both sides. */
@Mod(NEIRecipePanels.MODID)
public final class ForgeEntry {

    public ForgeEntry() {
        NEIRecipePanels.configDir = FMLPaths.CONFIGDIR.get();
        PanelConfig.load(NEIRecipePanels.configDir);

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(ForgeEntry::registerObjects);
        modBus.addListener(ForgeEntry::buildCreativeTabs);

        ForgeNet.register();

        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                PanelServer.onPlayerJoin(player);
            }
        });

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ForgeClient.init(modBus);
        }
    }

    private static void registerObjects(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                    .strength(0.3f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    // GTNH Material.wood: water and lava do not wash the panel off
                    .forceSolidOn()
                    .noCollission();
            NEIRecipePanels.recipePanelBlock = new RecipePanelBlock(props);
            helper.register(NEIRecipePanels.id("recipe_panel"), NEIRecipePanels.recipePanelBlock);
        });

        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, helper -> {
            NEIRecipePanels.recipePanelBlockEntity = BlockEntityType.Builder.of(
                    RecipePanelBlockEntity::new, NEIRecipePanels.recipePanelBlock).build(null);
            helper.register(NEIRecipePanels.id("recipe_panel"), NEIRecipePanels.recipePanelBlockEntity);
        });

        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            NEIRecipePanels.recipeBlueprintItem = new RecipeBlueprintItem(new Item.Properties().stacksTo(64));
            helper.register(NEIRecipePanels.id("recipe_blueprint"), NEIRecipePanels.recipeBlueprintItem);

            NEIRecipePanels.recipePanelItem = new RecipePanelItem(new Item.Properties().stacksTo(16));
            helper.register(NEIRecipePanels.id("recipe_panel"), NEIRecipePanels.recipePanelItem);
        });
    }

    private static void buildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(NEIRecipePanels.recipeBlueprintItem);
            event.accept(NEIRecipePanels.recipePanelItem);
        }
    }
}
