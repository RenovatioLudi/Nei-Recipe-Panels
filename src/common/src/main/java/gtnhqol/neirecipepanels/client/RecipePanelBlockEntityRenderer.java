package gtnhqol.neirecipepanels.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.block.RecipePanelBlock;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.config.PanelSettings;
import gtnhqol.neirecipepanels.recipe.RecipeSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
//#if >=26.1.2
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
//#endif

/**
 * Renders hung recipe panels on any block face, matching GTNH geometry (MAX_EXTENT = 0.92, REACH = 0.49, full-bright).
 */
//#if >=26.1.2
public final class RecipePanelBlockEntityRenderer
        implements BlockEntityRenderer<RecipePanelBlockEntity, RecipePanelBlockEntityRenderer.PanelRenderState> {
//#else
public final class RecipePanelBlockEntityRenderer implements BlockEntityRenderer<RecipePanelBlockEntity> {
//#endif

    //#if >=26.4
    /** The provider for the 26.4 client registry of block entity renderers. */
    public static net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<RecipePanelBlockEntity, PanelRenderState> provider() {
        return RecipePanelBlockEntityRenderer::new;
    }
    //#endif

    /** Panel quad size as a fraction of the block face (exact GTNH constant). */
    public static final float MAX_EXTENT = 0.92f;
    /** Offset from block centre toward the supporting face (exact GTNH constant: 0.5 - 0.01). */
    public static final float REACH = 0.5f - 0.01f;
    private static final int FULL_BRIGHT = 15728880;

    private static final int TEXT_OPAQUE = 0x404040;
    private static final int TEXT_TRANSPARENT = 0xFFFFFF;
    private static final int TEXT_CHANCE = 0xFFAA00;
    private static final int BG_SRC_W = 176;
    private static final int BG_SRC_H = 166;
    private static final int BG_BORDER = 5;
    private static final int TEX_SIZE = 256;

    //#if >=26.1.2
    private static final Identifier PANEL_BG = NEIRecipePanels.id("textures/gui/panel_bg.png");
    /** NEI's own backdrop, which GTNH uses; the bundled sheet covers running without NEI. */
    private static final Identifier NEI_BG = Identifier.parse("notenoughitems:textures/gui/recipebg.png");
    private final ItemModelResolver itemModelResolver;
    private final Font font;

    public RecipePanelBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
        this.font = context.font();
    }

    public static final class PanelRenderState extends BlockEntityRenderState {
        public Direction face = Direction.SOUTH;
        public boolean hasSnapshot;
        public boolean transparent;
        public boolean showStatus;
        public String statusKey = "";
        public Identifier drawn;
        public PanelLayout layout;
        public final List<RenderedSlot> items = new ArrayList<>();
    }

    public static final class RenderedSlot {
        public final PanelLayout.SlotBox box;
        public final ItemStackRenderState itemState = new ItemStackRenderState();
        public final String countText;
        public final String chanceText;

        RenderedSlot(PanelLayout.SlotBox box) {
            this.box = box;
            int count = box.stack().getCount();
            this.countText = count > 1 ? Integer.toString(count) : "";
            this.chanceText = formatChance(box.entry());
        }
    }

    @Override
    public PanelRenderState createRenderState() {
        return new PanelRenderState();
    }

    @Override
    public void extractRenderState(RecipePanelBlockEntity be, PanelRenderState state, float partialTicks,
            Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(be, state, breakProgress);
        state.items.clear();
        state.drawn = null;
        state.hasSnapshot = be.hasSnapshot();
        if (!state.hasSnapshot) return;

        state.face = be.getBlockState().getValue(RecipePanelBlock.FACING);
        PanelSettings settings = be.settings();
        state.transparent = settings.transparent;

        state.drawn = null;
        CompoundTag raw = be.getSnapshot();
        RecipeSnapshot snapshot = RecipeSnapshot.read(raw);
        if (snapshot == null) {
            state.showStatus = true;
            state.statusKey = "neirecipepanels.recipe.invalid";
            state.layout = PanelLayout.compute(null, settings);
            return;
        }
        if (NEIRecipePanels.client.isNeiLoaded() && PanelTextures.full(snapshot, settings)) {
            state.showStatus = true;
            state.statusKey = "neirecipepanels.render.capacity";
            state.layout = PanelLayout.compute(null, settings);
            return;
        }
        String nei = NEIRecipePanels.client.statusKey(snapshot);
        if (isHidden(nei)) {
            state.showStatus = true;
            state.statusKey = onPanel(nei);
            state.layout = PanelLayout.compute(null, settings);
            return;
        }

        state.showStatus = false;
        state.statusKey = "";
        if (NEIRecipePanels.client.isNeiLoaded()) {
            if (PanelClient.inAnimationRange(be, cameraPos)) PanelTextures.animate(snapshot, settings);
            state.drawn = PanelTextures.get(snapshot, settings);
            if (state.drawn == null) {
                state.showStatus = true;
                state.statusKey = PanelTextures.full(snapshot, settings) ? "neirecipepanels.render.capacity"
                        : PanelTextures.failed(snapshot, settings) ? "neirecipepanels.render.failed"
                        : "neirecipepanels.render.loading";
                state.layout = PanelLayout.compute(null, settings);
                return;
            }
        }
        state.layout = PanelLayout.compute(snapshot, settings);

        for (PanelLayout.SlotBox box : state.layout.inputSlots) {
            extractSlot(state, box, be.getLevel());
        }
        for (PanelLayout.SlotBox box : state.layout.outputSlots) {
            extractSlot(state, box, be.getLevel());
        }
        if (state.layout.catalystSlot != null) {
            extractSlot(state, state.layout.catalystSlot, be.getLevel());
        }
    }

    private void extractSlot(PanelRenderState state, PanelLayout.SlotBox box, net.minecraft.world.level.Level level) {
        if (box.stack().isEmpty()) return;
        RenderedSlot slot = new RenderedSlot(box);
        itemModelResolver.updateForTopItem(slot.itemState, box.stack(), ItemDisplayContext.GUI, level, null, 0);
        state.items.add(slot);
    }

    @Override
    public void submit(PanelRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
            CameraRenderState camera) {
        if (!state.hasSnapshot || state.layout == null) return;

        Direction face = state.face;
        // Back-face culling: skip if camera is behind the panel face.
        double centreX = state.blockPos.getX() + 0.5 - face.getStepX() * REACH;
        double centreY = state.blockPos.getY() + 0.5 - face.getStepY() * REACH;
        double centreZ = state.blockPos.getZ() + 0.5 - face.getStepZ() * REACH;
        Vec3 eye = camera.pos;
        if ((eye.x - centreX) * face.getStepX()
                + (eye.y - centreY) * face.getStepY()
                + (eye.z - centreZ) * face.getStepZ() <= 0) {
            return;
        }

        PanelLayout layout = state.layout;
        int side = layout.side;
        float half = MAX_EXTENT / 2f;
        float pxScale = MAX_EXTENT / side;

        poseStack.pushPose();
        beginFace(poseStack, face);

        if (state.drawn != null) {
            Identifier drawnTexture = state.drawn;
            collector.submitCustomGeometry(poseStack, RenderTypes.text(drawnTexture),
                    (pose, consumer) -> emitFullTexture(pose, consumer, half, 0.0f));
            poseStack.popPose();
            return;
        }

        // 1. Backdrop, slots, and crafting arrow
        RenderType rt = RenderTypes.text(NEIRecipePanels.client.isNeiLoaded() ? NEI_BG : PANEL_BG);
        collector.submitCustomGeometry(poseStack, rt, (pose, consumer) -> {
            if (!state.transparent || (state.showStatus && isPlaceholder(state.statusKey))) {
                emitNineSlice(pose, consumer, side, half, pxScale, 0.0f);
            }
            if (!state.showStatus) {
                for (PanelLayout.SlotBox box : layout.inputSlots) {
                    emitSlotQuad(pose, consumer, box, half, pxScale, 0.002f);
                }
                for (PanelLayout.SlotBox box : layout.outputSlots) {
                    emitSlotQuad(pose, consumer, box, half, pxScale, 0.002f);
                }
                if (layout.catalystSlot != null) {
                    emitSlotQuad(pose, consumer, layout.catalystSlot, half, pxScale, 0.002f);
                }
                emitTexQuad(pose, consumer, layout.arrowX, layout.arrowY, PanelLayout.ARROW_W, PanelLayout.ARROW_H,
                        180, 50, PanelLayout.ARROW_W, PanelLayout.ARROW_H, half, pxScale, 0.002f);
            }
        });

        // 2. Title & status text
        boolean placeholder = state.showStatus && isPlaceholder(state.statusKey);
        int textColor = 0xFF000000 | (state.transparent && !placeholder ? TEXT_TRANSPARENT : TEXT_OPAQUE);
        boolean shadow = false;
        if (!placeholder && !layout.title.isEmpty()) {
            String trimmed = font.plainSubstrByWidth(layout.title, side - 16);
            float tx = (side - font.width(trimmed)) * 0.5f;
            poseStack.pushPose();
            poseStack.translate(-half, half, 0.006f);
            poseStack.scale(pxScale, -pxScale, pxScale);
            collector.submitText(poseStack, tx, 5f, FormattedCharSequence.forward(trimmed, net.minecraft.network.chat.Style.EMPTY),
                    shadow, Font.DisplayMode.POLYGON_OFFSET, FULL_BRIGHT, textColor, 0, 0);
            poseStack.popPose();
        }

        if (state.showStatus) {
            Component msg = Component.translatable(state.statusKey);
            List<FormattedCharSequence> lines = font.split(msg, side - 16);
            float startY = (side - lines.size() * font.lineHeight) * 0.5f;
            poseStack.pushPose();
            poseStack.translate(-half, half, 0.006f);
            poseStack.scale(pxScale, -pxScale, pxScale);
            float y = startY;
            for (FormattedCharSequence line : lines) {
                float lx = (side - font.width(line)) * 0.5f;
                collector.submitText(poseStack, lx, y, line, shadow, Font.DisplayMode.POLYGON_OFFSET,
                        FULL_BRIGHT, textColor, 0, 0);
                y += font.lineHeight;
            }
            poseStack.popPose();
            poseStack.popPose();
            return;
        }

        // 3. Item stacks (upright +x right, +y up, +z toward viewer, flattened onto the panel plane)
        float itemScale = 16f * pxScale;
        for (RenderedSlot slot : state.items) {
            if (slot.itemState.isEmpty()) continue;
            float cx = -half + slot.box.centerX() * pxScale;
            float cy = half - slot.box.centerY() * pxScale;
            poseStack.pushPose();
            poseStack.translate(cx, cy, 0.008f);
            poseStack.scale(itemScale, itemScale, 0.01f);
            slot.itemState.submit(poseStack, collector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();

            // Count and chance badges
            if (!slot.countText.isEmpty() || !slot.chanceText.isEmpty()) {
                poseStack.pushPose();
                poseStack.translate(-half, half, 0.015f);
                poseStack.scale(pxScale, -pxScale, pxScale);
                if (!slot.countText.isEmpty()) {
                    float cw = font.width(slot.countText);
                    float bx = slot.box.centerX() + 8f - cw;
                    float by = slot.box.centerY() + 8f - font.lineHeight + 1f;
                    collector.submitText(poseStack, bx, by,
                            FormattedCharSequence.forward(slot.countText, net.minecraft.network.chat.Style.EMPTY),
                            true, Font.DisplayMode.POLYGON_OFFSET, FULL_BRIGHT, 0xFFFFFFFF, 0, 0);
                }
                if (!slot.chanceText.isEmpty()) {
                    poseStack.pushPose();
                    float chScale = 0.65f;
                    poseStack.translate(slot.box.x() + 1f, slot.box.y() + 1f, 0f);
                    poseStack.scale(chScale, chScale, 1f);
                    collector.submitText(poseStack, 0f, 0f,
                            FormattedCharSequence.forward(slot.chanceText, net.minecraft.network.chat.Style.EMPTY),
                            true, Font.DisplayMode.POLYGON_OFFSET, FULL_BRIGHT, 0xFF000000 | TEXT_CHANCE, 0, 0);
                    poseStack.popPose();
                }
                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }
    //#else
    private static final ResourceLocation PANEL_BG = NEIRecipePanels.id("textures/gui/panel_bg.png");
    /** NEI's own backdrop, which GTNH uses; the bundled sheet covers running without NEI. */
    private static final ResourceLocation NEI_BG = ResourceLocation.tryParse("notenoughitems:textures/gui/recipebg.png");
    private final ItemRenderer itemRenderer;
    private final Font font;

    public RecipePanelBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
        this.font = context.getFont();
    }

    @Override
    public void render(RecipePanelBlockEntity be, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (!be.hasSnapshot()) return;

        Direction face = be.getBlockState().getValue(RecipePanelBlock.FACING);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double centreX = be.getBlockPos().getX() + 0.5 - face.getStepX() * REACH;
        double centreY = be.getBlockPos().getY() + 0.5 - face.getStepY() * REACH;
        double centreZ = be.getBlockPos().getZ() + 0.5 - face.getStepZ() * REACH;
        if ((eye.x - centreX) * face.getStepX()
                + (eye.y - centreY) * face.getStepY()
                + (eye.z - centreZ) * face.getStepZ() <= 0) {
            return;
        }

        PanelSettings settings = be.settings();
        CompoundTag raw = be.getSnapshot();
        RecipeSnapshot snapshot = RecipeSnapshot.read(raw);
        boolean showStatus = false;
        String statusKey = "";
        if (snapshot == null) {
            showStatus = true;
            statusKey = "neirecipepanels.recipe.invalid";
        } else if (NEIRecipePanels.client.isNeiLoaded() && PanelTextures.full(snapshot, settings)) {
            showStatus = true;
            statusKey = "neirecipepanels.render.capacity";
        } else if (isHidden(NEIRecipePanels.client.statusKey(snapshot))) {
            showStatus = true;
            statusKey = onPanel(NEIRecipePanels.client.statusKey(snapshot));
        }

        ResourceLocation drawn = null;
        if (!showStatus && NEIRecipePanels.client.isNeiLoaded()) {
            if (PanelClient.inAnimationRange(be, eye)) PanelTextures.animate(snapshot, settings);
            drawn = PanelTextures.get(snapshot, settings);
            if (drawn == null) {
                showStatus = true;
                statusKey = PanelTextures.full(snapshot, settings) ? "neirecipepanels.render.capacity"
                        : PanelTextures.failed(snapshot, settings) ? "neirecipepanels.render.failed"
                        : "neirecipepanels.render.loading";
            }
        }

        PanelLayout layout = PanelLayout.compute(showStatus ? null : snapshot, settings);
        int side = layout.side;
        float half = MAX_EXTENT / 2f;
        float pxScale = MAX_EXTENT / side;

        poseStack.pushPose();
        beginFace(poseStack, face);

        // NEI's own drawing of the recipe, drawn once into a texture (see PanelTextures)
        if (drawn != null) {
            VertexConsumer quad = buffers.getBuffer(RenderType.text(drawn));
            emitFullTexture(poseStack.last(), quad, half, 0.0f);
            poseStack.popPose();
            return;
        }

        // 1. Backdrop, slots, and crafting arrow
        VertexConsumer consumer = buffers.getBuffer(RenderType.text(NEIRecipePanels.client.isNeiLoaded() ? NEI_BG : PANEL_BG));
        PoseStack.Pose pose = poseStack.last();
        boolean placeholder = showStatus && isPlaceholder(statusKey);
        if (!settings.transparent || placeholder) {
            emitNineSlice(pose, consumer, side, half, pxScale, 0.0f);
        }
        if (!showStatus) {
            for (PanelLayout.SlotBox box : layout.inputSlots) {
                emitSlotQuad(pose, consumer, box, half, pxScale, 0.002f);
            }
            for (PanelLayout.SlotBox box : layout.outputSlots) {
                emitSlotQuad(pose, consumer, box, half, pxScale, 0.002f);
            }
            if (layout.catalystSlot != null) {
                emitSlotQuad(pose, consumer, layout.catalystSlot, half, pxScale, 0.002f);
            }
            emitTexQuad(pose, consumer, layout.arrowX, layout.arrowY, PanelLayout.ARROW_W, PanelLayout.ARROW_H,
                    180, 50, PanelLayout.ARROW_W, PanelLayout.ARROW_H, half, pxScale, 0.002f);
        }

        // 2. Title & status text
        int textColor = settings.transparent && !placeholder ? TEXT_TRANSPARENT : TEXT_OPAQUE;
        boolean shadow = false;
        if (!placeholder && !layout.title.isEmpty()) {
            String trimmed = font.plainSubstrByWidth(layout.title, side - 16);
            float tx = (side - font.width(trimmed)) * 0.5f;
            poseStack.pushPose();
            poseStack.translate(-half, half, 0.006f);
            poseStack.scale(pxScale, -pxScale, pxScale);
            font.drawInBatch(trimmed, tx, 5f, textColor, shadow, poseStack.last().pose(), buffers,
                    Font.DisplayMode.POLYGON_OFFSET, 0, FULL_BRIGHT);
            poseStack.popPose();
        }

        if (showStatus) {
            Component msg = Component.translatable(statusKey);
            List<FormattedCharSequence> lines = font.split(msg, side - 16);
            float startY = (side - lines.size() * font.lineHeight) * 0.5f;
            poseStack.pushPose();
            poseStack.translate(-half, half, 0.006f);
            poseStack.scale(pxScale, -pxScale, pxScale);
            float y = startY;
            for (FormattedCharSequence line : lines) {
                float lx = (side - font.width(line)) * 0.5f;
                font.drawInBatch(line, lx, y, textColor, shadow, poseStack.last().pose(), buffers,
                        Font.DisplayMode.POLYGON_OFFSET, 0, FULL_BRIGHT);
                y += font.lineHeight;
            }
            poseStack.popPose();
            poseStack.popPose();
            return;
        }

        // 3. Item stacks & decorations
        float itemScale = 16f * pxScale;
        List<PanelLayout.SlotBox> all = new ArrayList<>(layout.inputSlots.size() + layout.outputSlots.size() + 1);
        all.addAll(layout.inputSlots);
        all.addAll(layout.outputSlots);
        if (layout.catalystSlot != null) all.add(layout.catalystSlot);

        for (PanelLayout.SlotBox box : all) {
            if (box.stack().isEmpty()) continue;
            float cx = -half + box.centerX() * pxScale;
            float cy = half - box.centerY() * pxScale;
            poseStack.pushPose();
            poseStack.translate(cx, cy, 0.008f);
            poseStack.scale(itemScale, itemScale, 0.01f);
            itemRenderer.renderStatic(box.stack(), ItemDisplayContext.GUI, FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, poseStack, buffers, be.getLevel(), 0);
            poseStack.popPose();

            String countText = box.stack().getCount() > 1 ? Integer.toString(box.stack().getCount()) : "";
            String chanceText = formatChance(box.entry());
            if (!countText.isEmpty() || !chanceText.isEmpty()) {
                poseStack.pushPose();
                poseStack.translate(-half, half, 0.015f);
                poseStack.scale(pxScale, -pxScale, pxScale);
                if (!countText.isEmpty()) {
                    float cw = font.width(countText);
                    float bx = box.centerX() + 8f - cw;
                    float by = box.centerY() + 8f - font.lineHeight + 1f;
                    font.drawInBatch(countText, bx, by, 0xFFFFFF, true, poseStack.last().pose(), buffers,
                            Font.DisplayMode.POLYGON_OFFSET, 0, FULL_BRIGHT);
                }
                if (!chanceText.isEmpty()) {
                    poseStack.pushPose();
                    float chScale = 0.65f;
                    poseStack.translate(box.x() + 1f, box.y() + 1f, 0f);
                    poseStack.scale(chScale, chScale, 1f);
                    font.drawInBatch(chanceText, 0f, 0f, TEXT_CHANCE, true, poseStack.last().pose(), buffers,
                            Font.DisplayMode.POLYGON_OFFSET, 0, FULL_BRIGHT);
                    poseStack.popPose();
                }
                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }
    //#endif

    private static String formatChance(RecipeSnapshot.SlotEntry entry) {
        if (entry == null || !entry.isChanced()) return "";
        if (Float.isNaN(entry.chance())) return "?%";
        int pct = Math.max(1, Math.round(entry.chance() * 100f));
        return pct + "%";
    }

    /** NEI's statuses with no recipe to draw. */
    private static boolean isHidden(String key) {
        return key.equals("neirecipepanels.recipe.missing") || key.equals("neirecipepanels.recipe.loading");
    }

    /** What a panel says for a status: "Waiting for NEI" is for tooltips and chat, the panel itself is loading. */
    private static String onPanel(String key) {
        return key.equals("neirecipepanels.recipe.loading") ? "neirecipepanels.render.loading" : key;
    }

    /**
     * GTNH's placeholder while a picture is not there (loading, failed, over capacity): always the backdrop, never a
     * title. A panel whose recipe is gone is drawn like any panel, so a hidden background stays hidden.
     */
    private static boolean isPlaceholder(String key) {
        return key.startsWith("neirecipepanels.render.");
    }

    private static void beginFace(PoseStack poseStack, Direction face) {
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.translate(-face.getStepX() * REACH, -face.getStepY() * REACH, -face.getStepZ() * REACH);
        orientOutward(poseStack, face);
    }

    private static void orientOutward(PoseStack poseStack, Direction face) {
        //#if >=26.3
        switch (face) {
            case NORTH -> poseStack.rotateDegrees(Axis.YP, 180f);
            case WEST -> poseStack.rotateDegrees(Axis.YP, -90f);
            case EAST -> poseStack.rotateDegrees(Axis.YP, 90f);
            case DOWN -> poseStack.rotateDegrees(Axis.XP, 90f);
            case UP -> poseStack.rotateDegrees(Axis.XP, -90f);
        //#else
        switch (face) {
            case NORTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180f));
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(-90f));
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(90f));
            case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(90f));
            case UP -> poseStack.mulPose(Axis.XP.rotationDegrees(-90f));
        //#endif
            case SOUTH -> {}
        }
    }

    /** One quad with the whole panel texture; the texture's first row is its top, so v runs 1 to 0 downwards. */
    private static void emitFullTexture(PoseStack.Pose pose, VertexConsumer consumer, float half, float z) {
        vertex(pose, consumer, -half, -half, z, 0f, 0f);
        vertex(pose, consumer, half, -half, z, 1f, 0f);
        vertex(pose, consumer, half, half, z, 1f, 1f);
        vertex(pose, consumer, -half, half, z, 0f, 1f);
    }

    private static void emitNineSlice(PoseStack.Pose pose, VertexConsumer consumer,
            int side, float half, float pxScale, float z) {
        int b = Math.min(BG_BORDER, side / 2);
        int[] dx = { 0, b, side - b, side };
        int[] dy = { 0, b, side - b, side };
        // NEI's recipebg.png starts 4 px in (GTNH PanelBackdrop); the bundled sheet starts at its corner
        int m = NEIRecipePanels.client.isNeiLoaded() ? 4 : 0;
        int[] sx = { m, m + BG_BORDER, m + BG_SRC_W - BG_BORDER, m + BG_SRC_W };
        int[] sy = { m, m + BG_BORDER, m + BG_SRC_H - BG_BORDER, m + BG_SRC_H };
        for (int ix = 0; ix < 3; ix++) {
            for (int iy = 0; iy < 3; iy++) {
                emitTexQuad(pose, consumer,
                        dx[ix], dy[iy], dx[ix + 1] - dx[ix], dy[iy + 1] - dy[iy],
                        sx[ix], sy[iy], sx[ix + 1] - sx[ix], sy[iy + 1] - sy[iy],
                        half, pxScale, z);
            }
        }
    }

    private static void emitSlotQuad(PoseStack.Pose pose, VertexConsumer consumer,
            PanelLayout.SlotBox box, float half, float pxScale, float z) {
        if (box.big()) {
            emitTexQuad(pose, consumer, box.x(), box.y(), 26, 26, 180, 20, 26, 26, half, pxScale, z);
        } else {
            emitTexQuad(pose, consumer, box.x(), box.y(), 18, 18, 180, 0, 18, 18, half, pxScale, z);
        }
    }

    private static void emitTexQuad(PoseStack.Pose pose, VertexConsumer consumer,
            float px, float py, float pw, float ph,
            float uPx, float vPx, float uW, float vH,
            float half, float pxScale, float z) {
        float x0 = -half + px * pxScale;
        float x1 = -half + (px + pw) * pxScale;
        float yTop = half - py * pxScale;
        float yBot = half - (py + ph) * pxScale;
        float u0 = uPx / TEX_SIZE;
        float u1 = (uPx + uW) / TEX_SIZE;
        float v0 = vPx / TEX_SIZE;
        float v1 = (vPx + vH) / TEX_SIZE;

        // Counter-clockwise facing +Z
        vertex(pose, consumer, x0, yBot, z, u0, v1);
        vertex(pose, consumer, x1, yBot, z, u1, v1);
        vertex(pose, consumer, x1, yTop, z, u1, v0);
        vertex(pose, consumer, x0, yTop, z, u0, v0);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer consumer,
            float x, float y, float z, float u, float v) {
        //#if >=1.21.1
        consumer.addVertex(pose, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(pose, 0f, 0f, 1f);
        //#else
        Matrix4f mat = pose.pose();
        Matrix3f norm = pose.normal();
        consumer.vertex(mat, x, y, z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(FULL_BRIGHT)
                .normal(norm, 0f, 0f, 1f)
                .endVertex();
        //#endif
    }

    /** Converts a world hit point on the panel face to the hovered recipe item stack, matching GTNH math. */
    public static ItemStack hoveredStack(RecipePanelBlockEntity tile, Direction face, Vec3 hitVec) {
        if (tile == null || !tile.hasSnapshot() || hitVec == null) return ItemStack.EMPTY;
        RecipeSnapshot snapshot = RecipeSnapshot.read(tile.getSnapshot());
        if (snapshot == null) return ItemStack.EMPTY;
        double rx = hitVec.x - (tile.getBlockPos().getX() + 0.5) + face.getStepX() * REACH;
        double ry = hitVec.y - (tile.getBlockPos().getY() + 0.5) + face.getStepY() * REACH;
        double rz = hitVec.z - (tile.getBlockPos().getZ() + 0.5) + face.getStepZ() * REACH;

        float lx;
        float ly;
        switch (face) {
            case NORTH -> { lx = (float) -rx; ly = (float) ry; }
            case WEST -> { lx = (float) rz; ly = (float) ry; }
            case EAST -> { lx = (float) -rz; ly = (float) ry; }
            case DOWN -> { lx = (float) rx; ly = (float) rz; }
            case UP -> { lx = (float) rx; ly = (float) -rz; }
            default -> { lx = (float) rx; ly = (float) ry; }
        }

        float half = MAX_EXTENT / 2f;
        float u = (lx + half) / (2f * half);
        float v = (ly + half) / (2f * half);
        if (u < 0f || u > 1f || v < 0f || v > 1f) return ItemStack.EMPTY;

        if (NEIRecipePanels.client.isNeiLoaded()) return PanelTextures.stackAt(snapshot, tile.settings(), u, 1f - v);
        PanelLayout layout = PanelLayout.compute(snapshot, tile.settings());
        return layout.stackAt((int) (layout.side * u), (int) (layout.side * (1f - v)));
    }
}
