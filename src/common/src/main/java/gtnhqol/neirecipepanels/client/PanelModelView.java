package gtnhqol.neirecipepanels.client;

//#if 1.20.1
import com.mojang.blaze3d.systems.RenderSystem;

/** The model-view matrix of the offscreen panel pass: identity, pushed back 11000 like vanilla's GUI pass. */
final class PanelModelView {
    private PanelModelView() {}

    static void push() {
        com.mojang.blaze3d.vertex.PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.setIdentity();
        mv.translate(0.0, 0.0, -11000.0);
    }

    static void pop() {
        RenderSystem.getModelViewStack().popPose();
    }
//#elif 1.21.1
import com.mojang.blaze3d.systems.RenderSystem;

/** The model-view matrix of the offscreen panel pass: identity, pushed back 11000 like vanilla's GUI pass. */
final class PanelModelView {
    private PanelModelView() {}

    static void push() {
        org.joml.Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        mv.translate(0f, 0f, -11000f);
    }

    static void pop() {
        RenderSystem.getModelViewStack().popMatrix();
    }
//#else
/** Only 1.20.1 and 1.21.1 draw panels through a framebuffer here. */
final class PanelModelView {
    private PanelModelView() {}
//#endif
}
