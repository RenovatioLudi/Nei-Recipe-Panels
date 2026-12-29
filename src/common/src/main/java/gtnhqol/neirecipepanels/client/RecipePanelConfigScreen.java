package gtnhqol.neirecipepanels.client;

import gtnhqol.neirecipepanels.NEIRecipePanels;
import gtnhqol.neirecipepanels.block.RecipePanelBlockEntity;
import gtnhqol.neirecipepanels.config.PanelSettings;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
//#if >=26.1.2
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
//#else
import net.minecraft.client.gui.GuiGraphics;
//#endif
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

/** Shift-right-click screen for renaming a placed panel and toggling its background (matches GTNH GuiRecipePanelConfig). */
public final class RecipePanelConfigScreen extends Screen {

    private final BlockPos pos;
    private final String initialName;
    private final boolean initialTransparent;

    private EditBox nameField;
    private Button transparentButton;
    private boolean transparent;
    private boolean saved;

    public RecipePanelConfigScreen(RecipePanelBlockEntity tile) {
        super(Component.translatable("neirecipepanels.config.title"));
        this.pos = tile.getBlockPos();
        PanelSettings settings = tile.settings();
        this.initialName = settings.customName;
        this.initialTransparent = settings.transparent;
        this.transparent = settings.transparent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int cy = height / 2;

        String currentText = nameField != null ? nameField.getValue() : initialName;
        nameField = new EditBox(font, cx - 100, cy - 30, 200, 20, Component.translatable("neirecipepanels.config.name"));
        nameField.setMaxLength(PanelSettings.MAX_NAME);
        nameField.setValue(currentText);
        addRenderableWidget(nameField);
        setInitialFocus(nameField);

        transparentButton = Button.builder(transparentLabel(), b -> {
            transparent = !transparent;
            transparentButton.setMessage(transparentLabel());
        }).bounds(cx - 100, cy, 200, 20).build();
        addRenderableWidget(transparentButton);

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(cx - 100, cy + 28, 200, 20).build());
    }

    private Component transparentLabel() {
        return Component.translatable(transparent
                ? "neirecipepanels.config.background.hidden"
                : "neirecipepanels.config.background.shown");
    }

    //#if >=26.1.2
    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && nameField != null && nameField.isFocused()) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
    //#else
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        if ((keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) && nameField != null && nameField.isFocused()) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    //#endif

    @Override
    public void onClose() {
        saveIfChanged();
        super.onClose();
    }

    @Override
    public void removed() {
        saveIfChanged();
        super.removed();
    }

    private void saveIfChanged() {
        if (saved || nameField == null) return;
        saved = true;
        String name = PanelSettings.trim(nameField.getValue().trim());
        if (name.equals(initialName) && transparent == initialTransparent) {
            return;
        }
        NEIRecipePanels.client.sendConfigurePanel(pos, name, transparent);
    }

    //#if >=26.4
    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(font, title, width / 2, height / 2 - 55, 0xFFFFFFFF);
        g.text(font, Component.translatable("neirecipepanels.config.name"), width / 2 - 100, height / 2 - 42, 0xFFA0A0A0);
    }
    //#elif >=26.1.2
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(font, title, width / 2, height / 2 - 55, 0xFFFFFFFF);
        g.text(font, Component.translatable("neirecipepanels.config.name"), width / 2 - 100, height / 2 - 42, 0xFFA0A0A0);
    }
    //#elif >=1.21.1
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 55, 0xFFFFFF);
        g.drawString(font, Component.translatable("neirecipepanels.config.name"), width / 2 - 100, height / 2 - 42, 0xA0A0A0);
    }
    //#else
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 55, 0xFFFFFF);
        g.drawString(font, Component.translatable("neirecipepanels.config.name"), width / 2 - 100, height / 2 - 42, 0xA0A0A0);
    }
    //#endif

    // GTNH only dims the world behind this screen; newer games would blur it too
    //#if >=26.4
    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        extractTransparentBackground(g);
    }
    //#elif >=26.1.2
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        extractTransparentBackground(g);
    }
    //#elif >=1.21.1
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(g);
    }
    //#endif

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
