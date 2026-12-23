package gtnhqol.neirecipepanels.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.neirecipepanels.client.PanelClient;
import net.minecraft.client.KeyboardHandler;
//#if >=26.1.2
import net.minecraft.client.input.KeyEvent;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NEI's recipe and usage keys over an imprinted panel item. NEI takes those keys on the loader's screen events, so the
 * panel has to see them first, as GTNH's PanelInputHandler.onHotkeyPressed does.
 */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {

    //#if >=26.1.2
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true, require = 1)
    private void neirecipepanels$keyPress(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (action != InputConstants.RELEASE && PanelClient.handleScreenKey(event)) ci.cancel();
    }
    //#else
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true, require = 1)
    private void neirecipepanels$keyPress(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (action != InputConstants.RELEASE && PanelClient.handleScreenKey(key, scanCode)) ci.cancel();
    }
    //#endif
}
