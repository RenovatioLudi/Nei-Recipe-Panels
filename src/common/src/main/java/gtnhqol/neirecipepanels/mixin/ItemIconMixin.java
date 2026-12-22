package gtnhqol.neirecipepanels.mixin;

import gtnhqol.neirecipepanels.client.PanelClient;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif

/** Every GUI item goes through this one method; see PanelClient.guiIcon. */
//#if <=1.21.1
@Mixin(GuiGraphics.class)
//#else
@Mixin(GuiGraphicsExtractor.class)
//#endif
public abstract class ItemIconMixin {

    //#if <=1.21.1
    @ModifyVariable(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V",
            at = @At("HEAD"), argsOnly = true, require = 0)
    //#else
    @ModifyVariable(method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At("HEAD"), argsOnly = true, require = 0)
    //#endif
    private ItemStack neirecipepanels$panelIcon(ItemStack stack) {
        return PanelClient.guiIcon(stack);
    }
}
