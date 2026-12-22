package soundcontrol.anchor;

import soundcontrol.AnchorWorldContext;
import soundcontrol.Compat;
import soundcontrol.SoundConfig;
import soundcontrol.gui.SoundControlScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ElementListWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class SoundAnchorScreen extends Screen {
    static final int LIST_TOP = 32;
    static final int ROW_HEIGHT = 54;

    private final Screen parent;
    private final String worldKey = AnchorWorldContext.currentKey();
    AnchorListWidget anchorList;
    private ButtonWidget createButton;

    public SoundAnchorScreen(Screen parent) {
        super(Text.translatable("text.soundcontrol.anchors.title"));
        this.parent = parent;
    }

    private int listBottom() {
        return this.height - (SoundConfig.getLegacyAnchorCount() > 0 ? 80 : 56);
    }

    @Override
    protected void init() {
        this.anchorList = new AnchorListWidget(this.client, this.width, listBottom() - LIST_TOP, LIST_TOP, ROW_HEIGHT);
        this.addDrawableChild(this.anchorList);

        this.createButton = this.addDrawableChild(ButtonWidget.builder(Text.translatable("text.soundcontrol.anchors.create"), button -> {
            double[] pos = Compat.playerPos();
            if (pos != null && AnchorWorldContext.currentKey() != null) {
                int nextNum = 1;
                while (zoneNameTaken("Zone " + nextNum)) nextNum++;
                SoundAnchor anchor = new SoundAnchor("Zone " + nextNum, Compat.dimensionKey(),
                    Math.floor(pos[0]) + 0.5, Math.floor(pos[1]), Math.floor(pos[2]) + 0.5, 16);
                SoundConfig.getAnchors().add(anchor);
                SoundConfig.saveSettings();
                refreshList();
            }
        }).dimensions(this.width / 2 - 100, this.height - 50, 200, 20).build());

        if (SoundConfig.getLegacyAnchorCount() > 0) {
            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("text.soundcontrol.anchors.import_legacy", SoundConfig.getLegacyAnchorCount()), b -> {
                        SoundConfig.importLegacyAnchors();
                        Compat.setScreen(new SoundAnchorScreen(this.parent));
                    }).dimensions(this.width / 2 - 140, this.height - 74, 280, 20).build());
        }

        this.addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, button -> this.close())
                .dimensions(this.width / 2 - 100, this.height - 26, 200, 20).build());

        refreshList();
    }

    private static boolean zoneNameTaken(String name) {
        for (SoundAnchor existing : SoundConfig.getAnchors()) if (name.equals(existing.getName())) return true;
        return false;
    }

    void refreshList() {
        this.anchorList.clear();
        for (SoundAnchor anchor : SoundConfig.getAnchors()) this.anchorList.add(new AnchorEntry(anchor, this));
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, SoundControlScreen.BACKDROP);
        context.fill(0, LIST_TOP, this.width, listBottom(), SoundControlScreen.LIST_PANEL);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 6, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("text.soundcontrol.anchors.subtitle"), this.width / 2, 18, 0xFFA0A0A0);
        Compat.icon(context, Compat.ICON_PLUS, this.createButton.getX() + 4, this.createButton.getY() + 2);
        if (this.anchorList.children().isEmpty()) {
            int mid = (LIST_TOP + listBottom()) / 2;
            context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("text.soundcontrol.anchors.empty"), this.width / 2, mid - 8, 0xFFCCCCCC);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("text.soundcontrol.anchors.empty_hint"), this.width / 2, mid + 6, 0xFF888888);
        }
    }

    @Override public void tick() {
        super.tick();
        if (!java.util.Objects.equals(worldKey, AnchorWorldContext.currentKey())) Compat.setScreen(null);
    }

    @Override public void close() { SoundConfig.flush(); Compat.setScreen(this.parent); }
    @Override public boolean shouldPause() { return false; }

    static class AnchorListWidget extends ElementListWidget<AnchorEntry> {
        AnchorListWidget(MinecraftClient client, int width, int height, int y, int itemHeight) {
            super(client, width, height, y, itemHeight);
        }
        @Override public int getRowWidth() { return Math.min(330, this.width - 24); }
        @Override public int getRowLeft() { return this.getX() + (this.width - getRowWidth() - 10) / 2; }
        @Override protected int getScrollbarX() { return getRowLeft() + getRowWidth() + 4; }
        @Override protected void drawMenuListBackground(DrawContext context) {}
        @Override protected void drawHeaderAndFooterSeparators(DrawContext context) {}
        void clear() { this.clearEntries(); }
        void add(AnchorEntry entry) { this.addEntry(entry); }
    }

    static class AnchorEntry extends ElementListWidget.Entry<AnchorEntry> {
        private final SoundAnchor anchor;
        private final SoundAnchorScreen parentScreen;
        private final ButtonWidget powerButton;
        private final TextFieldWidget nameBox;
        private final ButtonWidget eyeButton;
        private final ButtonWidget shapeButton;
        private final ButtonWidget moveButton;
        private final ButtonWidget deleteButton;
        private final ButtonWidget soundsButton;
        private final TextFieldWidget radiusBox;
        private final TextFieldWidget wBox;
        private final TextFieldWidget hBox;
        private final TextFieldWidget dBox;
        private long deleteArmedAt;

        AnchorEntry(SoundAnchor anchor, SoundAnchorScreen parentScreen) {
            this.anchor = anchor;
            this.parentScreen = parentScreen;
            var font = MinecraftClient.getInstance().textRenderer;

            this.powerButton = iconButton(b -> {
                this.anchor.setEnabled(!this.anchor.isEnabled());
                SoundConfig.saveSettings();
            });

            this.nameBox = new TextFieldWidget(font, 0, 0, 120, 16, Text.translatable("text.soundcontrol.anchors.name"));
            this.nameBox.setMaxLength(48);
            this.nameBox.setText(anchor.getName());
            this.nameBox.setChangedListener(name -> { this.anchor.setName(name); SoundConfig.saveSettings(); });

            this.eyeButton = iconButton(b -> {
                this.anchor.setShowRadius(!this.anchor.isShowRadius());
                SoundConfig.saveSettings();
            });

            this.shapeButton = iconButton(b -> {
                this.anchor.setShapeMode(isBox() ? "radius" : "box");
                updateShapeFields();
                SoundConfig.saveSettings();
            });

            this.moveButton = iconButton(b -> {
                double[] pos = Compat.playerPos();
                if (pos == null) return;
                this.anchor.setDimension(Compat.dimensionKey());
                this.anchor.setX(Math.floor(pos[0]) + 0.5);
                this.anchor.setY(Math.floor(pos[1]));
                this.anchor.setZ(Math.floor(pos[2]) + 0.5);
                SoundConfig.saveSettings();
            });
            this.moveButton.setTooltip(Tooltip.of(Text.translatable("text.soundcontrol.anchors.tip.move")));

            this.deleteButton = iconButton(b -> {
                long now = System.currentTimeMillis();
                if (now - this.deleteArmedAt > 3000) {
                    this.deleteArmedAt = now;
                    return;
                }
                SoundConfig.getAnchors().remove(this.anchor);
                SoundConfig.saveSettings();
                parentScreen.refreshList();
            });

            this.soundsButton = ButtonWidget.builder(Text.literal(""),
                b -> Compat.setScreen(new SoundAnchorEditScreen(parentScreen, this.anchor)))
                .dimensions(0, 0, 96, 20)
                .tooltip(Tooltip.of(Text.translatable("text.soundcontrol.anchors.tip.sounds")))
                .build();

            this.radiusBox = sizeBox(font, anchor.getRadius(), this.anchor::setRadius);
            this.wBox = sizeBox(font, anchor.getBoxW(), this.anchor::setBoxW);
            this.hBox = sizeBox(font, anchor.getBoxH(), this.anchor::setBoxH);
            this.dBox = sizeBox(font, anchor.getBoxD(), this.anchor::setBoxD);
            updateShapeFields();
        }

        private static ButtonWidget iconButton(ButtonWidget.PressAction onPress) {
            return ButtonWidget.builder(Text.literal(""), onPress).dimensions(0, 0, 20, 20).build();
        }

        private boolean isBox() {
            return "box".equals(this.anchor.getShapeMode());
        }

        private static TextFieldWidget sizeBox(net.minecraft.client.font.TextRenderer font, int value, java.util.function.IntConsumer setter) {
            TextFieldWidget box = new TextFieldWidget(font, 0, 0, 32, 16, Text.literal(""));
            box.setMaxLength(3);
            box.setText(String.valueOf(value));
            box.setChangedListener(text -> {
                try {
                    int v = Integer.parseInt(text.trim());
                    if (v >= 1 && v <= 999) { setter.accept(v); SoundConfig.saveSettings(); }
                } catch (NumberFormatException ignored) {}
            });
            return box;
        }

        private void updateShapeFields() {
            boolean box = isBox();
            this.radiusBox.visible = this.radiusBox.active = !box;
            this.wBox.visible = this.wBox.active = box;
            this.hBox.visible = this.hBox.active = box;
            this.dBox.visible = this.dBox.active = box;
            if (box) this.radiusBox.setFocused(false);
            else { this.wBox.setFocused(false); this.hBox.setFocused(false); this.dBox.setFocused(false); }
        }

        private static void place(net.minecraft.client.gui.widget.ClickableWidget widget, int x, int y) {
            widget.setX(x);
            widget.setY(y);
        }

        private String distanceText() {
            double[] pos = Compat.playerPos();
            if (pos == null) return "";
            if (!this.anchor.isInDimension(Compat.dimensionKey())) {
                return Text.translatable("text.soundcontrol.anchors.other_dim").getString();
            }
            double dx = pos[0] - this.anchor.getX(), dy = pos[1] - this.anchor.getY(), dz = pos[2] - this.anchor.getZ();
            long meters = Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
            return Text.translatable("text.soundcontrol.anchors.distance", meters).getString();
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, boolean hovered, float tickDelta) {
            int x = this.getContentX();
            int y = this.getContentY();
            var font = MinecraftClient.getInstance().textRenderer;
            int rowWidth = this.parentScreen.anchorList.getRowWidth();
            boolean on = this.anchor.isEnabled();
            boolean armed = System.currentTimeMillis() - this.deleteArmedAt <= 3000;

            context.fill(x - 2, y - 2, x + rowWidth, y + ROW_HEIGHT - 6, hovered ? 0x70000000 : 0x50000000);

            int right = x + rowWidth - 2;
            place(this.powerButton, x + 3, y + 1);
            place(this.deleteButton, right - 20, y + 1);
            place(this.moveButton, right - 42, y + 1);
            place(this.shapeButton, right - 64, y + 1);
            place(this.eyeButton, right - 86, y + 1);
            this.nameBox.setWidth(Math.max(40, right - 90 - (x + 27)));
            place(this.nameBox, x + 27, y + 3);

            this.powerButton.setTooltip(Tooltip.of(Text.translatable(on ? "text.soundcontrol.anchors.tip.enabled" : "text.soundcontrol.anchors.tip.disabled")));
            this.eyeButton.setTooltip(Tooltip.of(Text.translatable(this.anchor.isShowRadius() ? "text.soundcontrol.anchors.tip.visible" : "text.soundcontrol.anchors.tip.hidden")));
            this.shapeButton.setTooltip(Tooltip.of(Text.translatable(isBox() ? "text.soundcontrol.anchors.tip.box" : "text.soundcontrol.anchors.tip.sphere")));
            this.deleteButton.setTooltip(Tooltip.of(Text.translatable(armed ? "text.soundcontrol.anchors.tip.delete_confirm" : "text.soundcontrol.anchors.tip.delete")));
            this.soundsButton.setMessage(Text.translatable("text.soundcontrol.anchors.sounds", this.anchor.getSoundOverrides().size()));

            for (ButtonWidget b : List.of(this.powerButton, this.eyeButton, this.shapeButton, this.moveButton, this.deleteButton)) {
                b.render(context, mouseX, mouseY, tickDelta);
            }
            Compat.icon(context, on ? Compat.ICON_POWER_ON : Compat.ICON_POWER_OFF, this.powerButton.getX() + 2, this.powerButton.getY() + 2);
            Compat.icon(context, this.anchor.isShowRadius() ? Compat.ICON_EYE : Compat.ICON_EYE_OFF, this.eyeButton.getX() + 2, this.eyeButton.getY() + 2);
            Compat.icon(context, isBox() ? Compat.ICON_BOX : Compat.ICON_SPHERE, this.shapeButton.getX() + 2, this.shapeButton.getY() + 2);
            Compat.icon(context, Compat.ICON_PIN, this.moveButton.getX() + 2, this.moveButton.getY() + 2);
            Compat.icon(context, armed ? Compat.ICON_CONFIRM : Compat.ICON_TRASH, this.deleteButton.getX() + 2, this.deleteButton.getY() + 2);
            this.nameBox.setEditableColor(on ? 0xFFE0E0E0 : 0xFF707070);
            this.nameBox.render(context, mouseX, mouseY, tickDelta);

            int line = y + 27;
            int label = 0xFFA0A0A0;
            int cx = x + 6;
            if (isBox()) {
                for (Object[] part : new Object[][]{{"text.soundcontrol.anchors.size_w", this.wBox}, {"text.soundcontrol.anchors.size_h", this.hBox}, {"text.soundcontrol.anchors.size_d", this.dBox}}) {
                    String text = Text.translatable((String) part[0]).getString();
                    context.drawText(font, text, cx, line + 4, label, true);
                    cx += font.getWidth(text) + 3;
                    TextFieldWidget box = (TextFieldWidget) part[1];
                    place(box, cx, line);
                    box.render(context, mouseX, mouseY, tickDelta);
                    cx += 32 + 7;
                }
            } else {
                String text = Text.translatable("text.soundcontrol.anchors.radius").getString();
                context.drawText(font, text, cx, line + 4, label, true);
                cx += font.getWidth(text) + 4;
                place(this.radiusBox, cx, line);
                this.radiusBox.render(context, mouseX, mouseY, tickDelta);
                cx += 32 + 4;
                String unit = Text.translatable("text.soundcontrol.anchors.blocks").getString();
                context.drawText(font, unit, cx, line + 4, label, true);
                cx += font.getWidth(unit) + 8;
            }

            place(this.soundsButton, right - 96, line - 2);
            this.soundsButton.render(context, mouseX, mouseY, tickDelta);
            Compat.icon(context, Compat.ICON_NOTE, this.soundsButton.getX() + 3, this.soundsButton.getY() + 2);

            String distance = distanceText();
            int room = this.soundsButton.getX() - 6 - cx;
            if (!distance.isEmpty() && room > 20) {
                context.drawText(font, font.trimToWidth(distance, room), cx, line + 4, 0xFF808080, true);
            }
        }

        @Override
        public List<? extends net.minecraft.client.gui.Element> children() {
            List<net.minecraft.client.gui.Element> list = new ArrayList<>(List.of(
                this.powerButton, this.nameBox, this.eyeButton, this.shapeButton, this.moveButton, this.deleteButton, this.soundsButton));
            if (isBox()) { list.add(this.wBox); list.add(this.hBox); list.add(this.dBox); }
            else list.add(this.radiusBox);
            return list;
        }

        @Override
        public List<? extends net.minecraft.client.gui.Selectable> selectableChildren() {
            List<net.minecraft.client.gui.Selectable> list = new ArrayList<>(List.of(
                this.powerButton, this.nameBox, this.eyeButton, this.shapeButton, this.moveButton, this.deleteButton, this.soundsButton));
            if (isBox()) { list.add(this.wBox); list.add(this.hBox); list.add(this.dBox); }
            else list.add(this.radiusBox);
            return list;
        }
    }
}
