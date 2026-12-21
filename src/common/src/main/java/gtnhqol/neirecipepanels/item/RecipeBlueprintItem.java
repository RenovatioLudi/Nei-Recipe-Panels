package gtnhqol.neirecipepanels.item;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//#if >=26.1.2
import net.minecraft.world.item.component.TooltipDisplay;
//#elif 1.20.1
import net.minecraft.world.level.Level;
//#endif

/** Blank consumable. The NEI recipe-screen button spends one to imprint a {@link RecipePanelItem}. */
public class RecipeBlueprintItem extends Item {

    public RecipeBlueprintItem(Properties properties) {
        super(properties);
    }

    //#if >=26.1.2
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> out, TooltipFlag flag) {
        out.accept(Component.translatable("tooltip.neirecipepanels.blueprint.1").withStyle(ChatFormatting.GRAY));
        out.accept(Component.translatable("tooltip.neirecipepanels.blueprint.2").withStyle(ChatFormatting.GRAY));
    }
    //#elif >=1.21.1
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.neirecipepanels.blueprint.1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.neirecipepanels.blueprint.2").withStyle(ChatFormatting.GRAY));
    }
    //#else
    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.neirecipepanels.blueprint.1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.neirecipepanels.blueprint.2").withStyle(ChatFormatting.GRAY));
    }
    //#endif
}
