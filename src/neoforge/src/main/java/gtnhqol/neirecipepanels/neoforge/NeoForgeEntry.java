package gtnhqol.neirecipepanels.neoforge;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.item.RecipeBlueprintItem;
import gtnhqol.neirecipepanels.item.RecipePanelItem;
import gtnhqol.neirecipepanels.network.Packets;
import gtnhqol.neirecipepanels.network.PanelServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
//#if <26.4
import net.minecraft.world.level.block.SoundType;
//#else
import net.minecraft.world.level.block.sounds.BlockSoundSets;
//#endif
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

/** NeoForge common entry point (1.21.1 - 26.4): registries, config, packets, and server handlers. */
@Mod(NEIRecipePanels.MODID)
public final class NeoForgeEntry {

    public NeoForgeEntry(IEventBus modBus) {
        NEIRecipePanels.configDir = FMLPaths.CONFIGDIR.get();
        PanelConfig.load(NEIRecipePanels.configDir);

        NEIRecipePanels.restoringBlocks = level -> level.restoringBlockSnapshots;

        NEIRecipePanels.toPlayer = (player, packet) -> {
            if (!(packet instanceof CustomPacketPayload payload)) return;
            //#if >=26.1.2
            if (player.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(player, payload);
            //#else
            if (player.connection.hasChannel(payload.type().id())) PacketDistributor.sendToPlayer(player, payload);
            //#endif
        };

        modBus.addListener(NeoForgeEntry::registerObjects);
        modBus.addListener(NeoForgeEntry::registerConditions);
        modBus.addListener(NeoForgeEntry::buildCreativeTabs);
        modBus.addListener(NeoForgeEntry::registerPayloads);

        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                PanelServer.onPlayerJoin(player);
            }
        });
    }

    /** recipe.registerBlueprintRecipe=false leaves out both of the mod's crafting recipes, as in GTNH. */
    private static void registerConditions(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.CONDITION_CODECS,
                helper -> helper.register(NEIRecipePanels.id("blueprint_recipe"), BlueprintRecipe.CODEC));
    }

    private record BlueprintRecipe() implements ICondition {

        static final MapCodec<BlueprintRecipe> CODEC = MapCodec.unit(new BlueprintRecipe());

        @Override
        public boolean test(IContext context) {
            return PanelConfig.Recipe.registerBlueprintRecipe;
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    private static void registerObjects(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> {
            BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                    .strength(0.3f)
                    //#if <26.4
.sound(SoundType.WOOD)
//#else
.sound(BlockSoundSets.WOOD)
//#endif
                    .noOcclusion()
                    // GTNH Material.wood: water and lava do not wash the panel off
                    .forceSolidOn()
                    //#if >=26.1.2
                    .noCollision()
                    .setId(ResourceKey.create(Registries.BLOCK, NEIRecipePanels.id("recipe_panel")));
                    //#else
                    .noCollission();
                    //#endif
            NEIRecipePanels.recipePanelBlock = new RecipePanelBlock(props);
            helper.register(NEIRecipePanels.id("recipe_panel"), NEIRecipePanels.recipePanelBlock);
        });

        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> {
            //#if >=26.1.2
            NEIRecipePanels.recipePanelBlockEntity = new BlockEntityType<>(
                    RecipePanelBlockEntity::new, NEIRecipePanels.recipePanelBlock);
            //#else
            NEIRecipePanels.recipePanelBlockEntity = BlockEntityType.Builder.of(
                    RecipePanelBlockEntity::new, NEIRecipePanels.recipePanelBlock).build(null);
            //#endif
            helper.register(NEIRecipePanels.id("recipe_panel"), NEIRecipePanels.recipePanelBlockEntity);
        });

        event.register(Registries.ITEM, helper -> {
            Item.Properties bpProps = new Item.Properties().stacksTo(64)
                    //#if >=26.1.2
                    .setId(ResourceKey.create(Registries.ITEM, NEIRecipePanels.id("recipe_blueprint")));
                    //#else
                    ;
                    //#endif
            NEIRecipePanels.recipeBlueprintItem = new RecipeBlueprintItem(bpProps);
            helper.register(NEIRecipePanels.id("recipe_blueprint"), NEIRecipePanels.recipeBlueprintItem);

            Item.Properties panelProps = new Item.Properties().stacksTo(16)
                    //#if >=26.1.2
                    .setId(ResourceKey.create(Registries.ITEM, NEIRecipePanels.id("recipe_panel")));
                    //#else
                    ;
                    //#endif
            NEIRecipePanels.recipePanelItem = new RecipePanelItem(panelProps);
            helper.register(NEIRecipePanels.id("recipe_panel"), NEIRecipePanels.recipePanelItem);
        });
    }

    private static void buildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(NEIRecipePanels.recipeBlueprintItem);
            event.accept(NEIRecipePanels.recipePanelItem);
        }
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(Packets.MakePanel.TYPE, Packets.MakePanel.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) {
                PanelServer.handleMakePanel(player, payload.snapshotBytes());
            }
        });
        registrar.playToServer(Packets.ConfigurePanel.TYPE, Packets.ConfigurePanel.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) {
                PanelServer.handleConfigurePanel(player, payload.pos(), payload.name(), payload.transparent());
            }
        });
        registrar.playToClient(Packets.SyncConfig.TYPE, Packets.SyncConfig.CODEC,
                (payload, ctx) -> ClientHandlers.onSyncConfig(payload));
    }
}
