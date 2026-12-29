package gtnhqol.neirecipepanels.fabric;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.config.PanelConfig;
import gtnhqol.neirecipepanels.item.RecipeBlueprintItem;
import gtnhqol.neirecipepanels.item.RecipePanelItem;
import gtnhqol.neirecipepanels.network.Packets;
import gtnhqol.neirecipepanels.network.PanelServer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
//#if >=1.21.1
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
//#endif
//#if >=26.1.2
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
//#elif >=1.21.1
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
//#else
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.network.FriendlyByteBuf;
//#endif
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
//#if >=1.21.1
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//#endif
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
//#if <26.4
import net.minecraft.world.level.block.SoundType;
//#else
import net.minecraft.world.level.block.sounds.BlockSoundSets;
//#endif
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Fabric common entry point (1.20.1 - 26.4). */
public final class FabricEntry implements ModInitializer {

    @Override
    public void onInitialize() {
        NEIRecipePanels.configDir = FabricLoader.getInstance().getConfigDir();
        PanelConfig.load(NEIRecipePanels.configDir);

        // recipe.registerBlueprintRecipe=false leaves out both of the mod's crafting recipes, as in GTNH
        //#if >=1.21.1
        ResourceConditions.register(BlueprintRecipe.TYPE);
        //#else
        ResourceConditions.register(NEIRecipePanels.id("blueprint_recipe"),
                json -> PanelConfig.Recipe.registerBlueprintRecipe);
        //#endif

        BlockBehaviour.Properties blockProps = BlockBehaviour.Properties.of()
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
        NEIRecipePanels.recipePanelBlock = Registry.register(
                BuiltInRegistries.BLOCK, NEIRecipePanels.id("recipe_panel"), new RecipePanelBlock(blockProps));

        NEIRecipePanels.recipePanelBlockEntity = Registry.register(
                BuiltInRegistries.BLOCK_ENTITY_TYPE,
                NEIRecipePanels.id("recipe_panel"),
                FabricBlockEntityTypeBuilder.create(RecipePanelBlockEntity::new, NEIRecipePanels.recipePanelBlock).build());

        Item.Properties bpProps = new Item.Properties().stacksTo(64)
                //#if >=26.1.2
                .setId(ResourceKey.create(Registries.ITEM, NEIRecipePanels.id("recipe_blueprint")));
                //#else
                ;
                //#endif
        NEIRecipePanels.recipeBlueprintItem = Registry.register(
                BuiltInRegistries.ITEM, NEIRecipePanels.id("recipe_blueprint"), new RecipeBlueprintItem(bpProps));

        Item.Properties panelProps = new Item.Properties().stacksTo(16)
                //#if >=26.1.2
                .setId(ResourceKey.create(Registries.ITEM, NEIRecipePanels.id("recipe_panel")));
                //#else
                ;
                //#endif
        NEIRecipePanels.recipePanelItem = Registry.register(
                BuiltInRegistries.ITEM, NEIRecipePanels.id("recipe_panel"), new RecipePanelItem(panelProps));

        //#if >=26.1.2
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> {
            entries.accept(NEIRecipePanels.recipeBlueprintItem);
            entries.accept(NEIRecipePanels.recipePanelItem);
        });
        //#else
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> {
            entries.accept(NEIRecipePanels.recipeBlueprintItem);
            entries.accept(NEIRecipePanels.recipePanelItem);
        });
        //#endif

        //#if >=26.1.2
        PayloadTypeRegistry.serverboundPlay().register(Packets.MakePanel.TYPE, Packets.MakePanel.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Packets.ConfigurePanel.TYPE, Packets.ConfigurePanel.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Packets.SyncConfig.TYPE, Packets.SyncConfig.CODEC);
        //#elif >=1.21.1
        PayloadTypeRegistry.playC2S().register(Packets.MakePanel.TYPE, Packets.MakePanel.CODEC);
        PayloadTypeRegistry.playC2S().register(Packets.ConfigurePanel.TYPE, Packets.ConfigurePanel.CODEC);
        PayloadTypeRegistry.playS2C().register(Packets.SyncConfig.TYPE, Packets.SyncConfig.CODEC);
        //#endif

        //#if >=1.21.1
        ServerPlayNetworking.registerGlobalReceiver(Packets.MakePanel.TYPE,
                (payload, ctx) -> PanelServer.handleMakePanel(ctx.player(), payload.snapshotBytes()));
        ServerPlayNetworking.registerGlobalReceiver(Packets.ConfigurePanel.TYPE,
                (payload, ctx) -> PanelServer.handleConfigurePanel(ctx.player(), payload.pos(), payload.name(), payload.transparent()));

        NEIRecipePanels.toPlayer = (player, packet) -> {
            if (packet instanceof CustomPacketPayload payload && ServerPlayNetworking.canSend(player, payload.type())) {
                ServerPlayNetworking.send(player, payload);
            }
        };
        //#else
        ServerPlayNetworking.registerGlobalReceiver(Packets.MAKE_PANEL, (server, player, handler, buf, sender) -> {
            Packets.MakePanel packet = Packets.MakePanel.read(buf);
            server.execute(() -> PanelServer.handleMakePanel(player, packet.snapshotBytes()));
        });
        ServerPlayNetworking.registerGlobalReceiver(Packets.CONFIGURE_PANEL, (server, player, handler, buf, sender) -> {
            Packets.ConfigurePanel packet = Packets.ConfigurePanel.read(buf);
            server.execute(() -> PanelServer.handleConfigurePanel(player, packet.pos(), packet.name(), packet.transparent()));
        });

        NEIRecipePanels.toPlayer = (player, packet) -> {
            // no canSend check: at join a 1.20.1 client has not listed its channels yet, and a client without the mod ignores this
            if (packet instanceof Packets.SyncConfig p) {
                FriendlyByteBuf buf = PacketByteBufs.create();
                p.write(buf);
                ServerPlayNetworking.send(player, Packets.SYNC_CONFIG, buf);
            }
        };
        //#endif

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> PanelServer.onPlayerJoin(handler.player));
    }

    //#if >=26.4
    private record BlueprintRecipe() implements ResourceCondition {

        static final ResourceConditionType<BlueprintRecipe> TYPE = ResourceConditionType.create(
                NEIRecipePanels.id("blueprint_recipe"), MapCodec.unit(new BlueprintRecipe()));

        @Override
        public ResourceConditionType<?> getType() {
            return TYPE;
        }

        @Override
        public boolean test(net.minecraft.core.HolderGetter.Provider registries) {
            return PanelConfig.Recipe.registerBlueprintRecipe;
        }
    }
    //#elif >=26.1.2
    private record BlueprintRecipe() implements ResourceCondition {

        static final ResourceConditionType<BlueprintRecipe> TYPE = ResourceConditionType.create(
                NEIRecipePanels.id("blueprint_recipe"), MapCodec.unit(new BlueprintRecipe()));

        @Override
        public ResourceConditionType<?> getType() {
            return TYPE;
        }

        @Override
        public boolean test(net.minecraft.resources.RegistryOps.RegistryInfoLookup registries) {
            return PanelConfig.Recipe.registerBlueprintRecipe;
        }
    }
    //#elif >=1.21.1
    private record BlueprintRecipe() implements ResourceCondition {

        static final ResourceConditionType<BlueprintRecipe> TYPE = ResourceConditionType.create(
                NEIRecipePanels.id("blueprint_recipe"), MapCodec.unit(new BlueprintRecipe()));

        @Override
        public ResourceConditionType<?> getType() {
            return TYPE;
        }

        @Override
        public boolean test(net.minecraft.core.HolderLookup.Provider registries) {
            return PanelConfig.Recipe.registerBlueprintRecipe;
        }
    }
    //#endif
}
