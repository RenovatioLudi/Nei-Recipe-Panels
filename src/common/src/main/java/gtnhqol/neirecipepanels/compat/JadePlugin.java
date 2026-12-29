package gtnhqol.neirecipepanels.compat;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.client.RecipePanelBlockEntityRenderer;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.theme.IThemeHelper;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
import snownee.jade.api.JadeIds;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.JadeUI;
//#elif >=1.21.1
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.JadeIds;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;
//#else
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.Identifiers;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;
//#endif

/**
 * GTNH's Waila support (PanelWailaProvider): looking at a slot of a hung panel shows that recipe item in place of the
 * panel. Jade is Waila's successor; this class is only loaded when Jade is installed.
 */
@WailaPlugin
public final class JadePlugin implements IWailaPlugin {

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        PanelStack provider = new PanelStack();
        registration.registerBlockIcon(provider, RecipePanelBlock.class);
        registration.registerBlockComponent(provider, RecipePanelBlock.class);
    }

    private static final class PanelStack implements IBlockComponentProvider {

        private static ItemStack stack(BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof RecipePanelBlockEntity panel)) return ItemStack.EMPTY;
            return RecipePanelBlockEntityRenderer.hoveredStack(panel,
                    accessor.getBlockState().getValue(RecipePanelBlock.FACING), accessor.getHitResult().getLocation());
        }

        //#if >=26.1.2
        @Override
        public Identifier getUid() {
            return NEIRecipePanels.id("panel_stack");
        }

        @Override
        public Element getIcon(BlockAccessor accessor, IPluginConfig config, Element current) {
            ItemStack stack = stack(accessor);
            return stack.isEmpty() ? current : JadeUI.item(stack);
        }
        //#else
        @Override
        public ResourceLocation getUid() {
            return NEIRecipePanels.id("panel_stack");
        }

        @Override
        public IElement getIcon(BlockAccessor accessor, IPluginConfig config, IElement current) {
            ItemStack stack = stack(accessor);
            return stack.isEmpty() ? current : IElementHelper.get().item(stack);
        }
        //#endif

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            ItemStack stack = stack(accessor);
            if (stack.isEmpty()) return;
            //#if >=1.21.1
            tooltip.replace(JadeIds.CORE_OBJECT_NAME, IThemeHelper.get().title(stack.getHoverName()));
            //#else
            tooltip.remove(Identifiers.CORE_OBJECT_NAME);
            tooltip.add(0, IThemeHelper.get().title(stack.getHoverName()), Identifiers.CORE_OBJECT_NAME);
            //#endif
        }
    }
}
