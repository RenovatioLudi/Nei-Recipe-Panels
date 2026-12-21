package gtnhqol.neirecipepanels.client;

//#if 26.2
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.renderer.RenderPipelines;
//#elif 26.3
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
//#endif
//#if 26.3
import net.minecraft.client.renderer.RenderPipelines;
//#endif
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;

/** The 26.2 to 26.4 graphics calls that changed names between versions, kept apart from PanelTextures. */
final class PanelGpu {
    private PanelGpu() {}

    static TextureTarget newTarget(int px) {
        //#if 26.2
        return new TextureTarget("neirecipepanels panel", px, px, true, GpuFormat.RGBA8_UNORM);
        //#else
        return new TextureTarget("neirecipepanels panel", px, px, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        //#endif
    }

    static void clear(RenderTarget target) {
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(),
                new Vector4f(0f, 0f, 0f, 0f), target.getDepthTexture(), 1.0);
    }

    /** A texture that borrows the target's colour attachment. */
    static final class Borrowed extends AbstractTexture {
        Borrowed(RenderTarget target) {
            this.texture = target.getColorTexture();
            this.textureView = target.getColorTextureView();
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }

        @Override
        protected void releaseTextures() {}

        @Override
        public void close() {}
    }

    static void blit(GuiGraphicsExtractor g, Identifier id, int x, int y, int u, int v, int w, int h, int uw, int vh,
            int texW, int texH) {
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, uw, vh, texW, texH);
    }
}
