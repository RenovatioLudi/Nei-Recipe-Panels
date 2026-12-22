package gtnhqol.neirecipepanels.client;

//#if 26.1.2
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.renderer.RenderPipelines;
//#elif 26.2
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.RenderPipelines;
//#elif 26.3 26.4
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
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
import java.nio.ByteBuffer;
import java.util.function.Consumer;
import org.lwjgl.system.MemoryUtil;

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

    /**
     * The mipmapped texture a panel is shown from. GTNH's panel texture has mipmaps, and a render target has none, so the
     * target is read back and every level is filled from it.
     */
    static final class Picture {
        private final GpuTexture texture;
        private final GpuTextureView view;
        private final int px;
        private final int levels;
        boolean filled;

        Picture(int px) {
            this.px = px;
            this.levels = 32 - Integer.numberOfLeadingZeros(px);
            int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
            //#if 26.1.2
            texture = RenderSystem.getDevice().createTexture("neirecipepanels picture", usage, TextureFormat.RGBA8, px, px, 1,
                    levels);
            //#else
            texture = RenderSystem.getDevice().createTexture("neirecipepanels picture", usage, GpuFormat.RGBA8_UNORM, px, px,
                    1, levels);
            //#endif
            view = RenderSystem.getDevice().createTextureView(texture);
        }

        /** RGBA pixels of level 0; each further level is a 2x2 average of the one above, as glGenerateMipmap does. */
        void upload(ByteBuffer pixels) {
            int size = px;
            ByteBuffer level = MemoryUtil.memAlloc(px * px * 4);
            try {
                MemoryUtil.memCopy(pixels, level);
                for (int mip = 0; mip < levels; mip++) {
                    //#if 26.1.2
                    RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, level, NativeImage.Format.RGBA,
                            mip, 0, 0, 0, size, size);
                    //#else
                    RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, level, mip, 0, 0, 0, size, size);
                    //#endif
                    int half = Math.max(1, size / 2);
                    // in place: a smaller level never overwrites a pixel it has yet to read
                    for (int y = 0; y < half; y++) {
                        for (int x = 0; x < half; x++) {
                            int from = (y * 2 * size + x * 2) * 4;
                            int right = size > 1 ? 4 : 0, down = size > 1 ? size * 4 : 0;
                            for (int c = 0; c < 4; c++) {
                                int sum = (level.get(from + c) & 255) + (level.get(from + right + c) & 255)
                                        + (level.get(from + down + c) & 255) + (level.get(from + down + right + c) & 255);
                                level.put((y * half + x) * 4 + c, (byte) ((sum + 2) / 4));
                            }
                        }
                    }
                    size = half;
                    level.limit(size * size * 4);
                }
            } finally {
                MemoryUtil.memFree(level);
            }
            filled = true;
        }

        void close() {
            view.close();
            texture.close();
        }
    }

    /** Reads a px by px target back; `done` gets its RGBA bytes, bottom row first, a frame or so later. */
    static void read(RenderTarget target, int px, Consumer<ByteBuffer> done) {
        GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "neirecipepanels readback",
                GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) px * px * 4);
        Runnable finish = () -> {
            //#if 26.1.2
            try (GpuBuffer.MappedView mapped = RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, true,
                    false)) {
            //#else
            try (GpuBufferSlice.MappedView mapped = buffer.map(true, false)) {
            //#endif
                done.accept(mapped.data());
            }
            buffer.close();
        };
        //#if 26.4
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(target.getColorTexture(), buffer, 0L, 0);
        RenderSystem.queueFencedTask(finish);
        //#else
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(target.getColorTexture(), buffer, 0L, finish, 0);
        //#endif
    }

    /** Registers the picture as the texture `id`, without taking over its lifetime. */
    static void register(Identifier id, Picture picture) {
        //#if 26.1.2 26.2 26.3
        Minecraft.getInstance().getTextureManager().register(id, new Borrowed(picture));
        //#else
        TextureHandle handle = new TextureHandle() {
            @Override
            public com.mojang.renderpearl.api.textures.GpuTextureView textureView() {
                return picture.view;
            }

            @Override
            public com.mojang.renderpearl.api.textures.GpuSampler sampler() {
                return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
            }
        };
        Minecraft.getInstance().getTextureManager().registerProvider(id,
                new ExternalTextureProvider(handle, (name, path) -> {}));
        //#endif
    }

    //#if 26.1.2 26.2 26.3
    /** A texture that borrows the picture's. */
    static final class Borrowed extends AbstractTexture {
        Borrowed(Picture picture) {
            this.texture = picture.texture;
            this.textureView = picture.view;
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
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
            renderer.endFrame(); // lets the item atlas draw animated items again
        } finally {
            window.width = w;
            window.height = h;
            window.guiScale = scale;
            main.set(owner, old);
        }
    }
}
