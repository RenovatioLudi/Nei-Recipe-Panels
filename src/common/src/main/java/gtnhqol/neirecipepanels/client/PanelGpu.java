package gtnhqol.neirecipepanels.client;

//#if 26.1.2
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.renderer.RenderPipelines;
//#elif 26.2
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.renderer.RenderPipelines;
//#elif 26.3 26.4
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
//#endif
//#if 26.3
import net.minecraft.client.renderer.RenderPipelines;
//#elif 26.4
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
//#endif
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#if 26.1.2 26.2 26.3
import net.minecraft.client.renderer.texture.AbstractTexture;
//#endif
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;

/** The 26.2 to 26.4 graphics calls that changed names between versions, kept apart from PanelTextures. */
final class PanelGpu {
    private PanelGpu() {}

    static TextureTarget newTarget(int px) {
        //#if 26.1.2
        return new TextureTarget("neirecipepanels panel", px, px, true);
        //#elif 26.2
        return new TextureTarget("neirecipepanels panel", px, px, true, GpuFormat.RGBA8_UNORM);
        //#else
        return new TextureTarget("neirecipepanels panel", px, px, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        //#endif
    }

    static void clear(RenderTarget target) {
        //#if 26.1.2
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(), 0,
                target.getDepthTexture(), 1.0);
        //#else
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(),
                new Vector4f(0f, 0f, 0f, 0f), target.getDepthTexture(), 1.0);
        //#endif
    }

    /** Registers the target's colour attachment as the texture `id`, without taking over its lifetime. */
    static void register(Identifier id, RenderTarget target) {
        //#if 26.1.2 26.2 26.3
        Minecraft.getInstance().getTextureManager().register(id, new Borrowed(target));
        //#else
        TextureHandle handle = new TextureHandle() {
            @Override
            public com.mojang.renderpearl.api.textures.GpuTextureView textureView() {
                return target.getColorTextureView();
            }

            @Override
            public com.mojang.renderpearl.api.textures.GpuSampler sampler() {
                return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            }
        };
        Minecraft.getInstance().getTextureManager().registerProvider(id,
                new ExternalTextureProvider(handle, (name, path) -> {}));
        //#endif
    }

    //#if 26.1.2 26.2 26.3
    /** A texture that borrows the target's colour attachment. */
    static final class Borrowed extends AbstractTexture {
        Borrowed(RenderTarget target) {
            this.texture = target.getColorTexture();
            this.textureView = target.getColorTextureView();
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }

        protected void releaseTextures() {}

        @Override
        public void close() {}
    }
    //#endif

    static void blit(GuiGraphicsExtractor g, Identifier id, int x, int y, int u, int v, int w, int h, int uw, int vh,
            int texW, int texH) {
        //#if 26.1.2 26.2 26.3
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, uw, vh, texW, texH);
        //#else
        g.blit(GuiPipeline.TEXTURED, id, x, y, u, v, w, h, uw, vh, texW, texH);
        //#endif
    }

    private static java.lang.reflect.Field field(Class<?> c, String name) throws ReflectiveOperationException {
        java.lang.reflect.Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static GuiRenderer newRenderer(Minecraft mc, GuiRenderState state) {
        //#if 26.1.2
        return new GuiRenderer(state, mc.renderBuffers().bufferSource(),
                mc.gameRenderer.getFeatureRenderDispatcher().getSubmitNodeStorage(),
                mc.gameRenderer.getFeatureRenderDispatcher(), java.util.List.of());
        //#else
        return new GuiRenderer(state, mc.gameRenderer.featureRenderDispatcher(), java.util.List.of());
        //#endif
    }

    /** Runs the renderer once with `target` standing in for the main render target and a px-sized GUI. */
    static void draw(Minecraft mc, GuiRenderer renderer, RenderTarget target, int px, int ss)
            throws ReflectiveOperationException {
        //#if 26.1.2
        WindowRenderState window = mc.gameRenderer.getGameRenderState().windowRenderState;
        java.lang.reflect.Field main = field(Minecraft.class, "mainRenderTarget");
        Object owner = mc;
        java.lang.reflect.Field fog = field(net.minecraft.client.renderer.GameRenderer.class, "fogRenderer");
        //#else
        WindowRenderState window = mc.gameRenderer.gameRenderState().windowRenderState;
        java.lang.reflect.Field main = field(net.minecraft.client.renderer.GameRenderer.class, "mainRenderTarget");
        Object owner = mc.gameRenderer;
        //#endif
        Object old = main.get(owner);
        int w = window.width, h = window.height, scale = window.guiScale;
        try {
            main.set(owner, target);
            window.width = px;
            window.height = px;
            window.guiScale = ss;
            //#if 26.1.2
            renderer.render(((net.minecraft.client.renderer.fog.FogRenderer) fog.get(mc.gameRenderer))
                    .getBuffer(net.minecraft.client.renderer.fog.FogRenderer.FogMode.NONE));
            //#else
            renderer.render();
            //#endif
        } finally {
            window.width = w;
            window.height = h;
            window.guiScale = scale;
            main.set(owner, old);
        }
    }
}
