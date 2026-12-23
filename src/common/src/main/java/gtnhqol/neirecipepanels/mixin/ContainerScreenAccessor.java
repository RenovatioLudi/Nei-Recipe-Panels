package gtnhqol.neirecipepanels.mixin;

//#if >=26.4
import net.minecraft.client.gui.components.inventory.SlotWidget;
//#endif
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
//#if >=26.4
import org.spongepowered.asm.mixin.gen.Invoker;
//#else
import org.spongepowered.asm.mixin.gen.Accessor;
//#endif

/** The slot under the mouse of a container screen. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {

    //#if >=26.4
    @Invoker("getHoveredSlot")
    SlotWidget neirecipepanels$hoveredWidget();
    //#else
    @Accessor("hoveredSlot")
    Slot neirecipepanels$hoveredSlot();
    //#endif
}
