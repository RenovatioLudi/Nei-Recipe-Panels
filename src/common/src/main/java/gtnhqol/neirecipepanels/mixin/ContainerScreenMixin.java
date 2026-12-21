package gtnhqol.neirecipepanels.mixin;

import gtnhqol.neirecipepanels.client.PanelClient;
//#if >=26.1.2
import net.minecraft.client.input.KeyEvent;
//#endif
//#if >=26.4
import net.minecraft.client.gui.components.inventory.SlotWidget;
//#endif
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Intercepts R / U over an imprinted Recipe Panel item in container screens so the encoded recipe (or result usages)
 * opens instead of the panel item's own wipe recipe.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {

    //#if >=26.4
    @Shadow
    protected abstract SlotWidget getHoveredSlot();
    //#else
    @Shadow
    protected Slot hoveredSlot;
    //#endif

    //#if >=26.4
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void neirecipepanels$keyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        SlotWidget widget = getHoveredSlot();
        Slot slot = widget == null ? null : widget.slot();
        if (PanelClient.handleContainerKey((AbstractContainerScreen<?>) (Object) this, slot, event.key())) {
            cir.setReturnValue(true);
        }
    }
    //#elif >=26.1.2
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void neirecipepanels$keyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (PanelClient.handleContainerKey((AbstractContainerScreen<?>) (Object) this, hoveredSlot, event.key())) {
            cir.setReturnValue(true);
        }
    }
    //#else
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void neirecipepanels$keyPressed(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (PanelClient.handleContainerKey((AbstractContainerScreen<?>) (Object) this, hoveredSlot, keyCode)) {
            cir.setReturnValue(true);
        }
    }
    //#endif
}
