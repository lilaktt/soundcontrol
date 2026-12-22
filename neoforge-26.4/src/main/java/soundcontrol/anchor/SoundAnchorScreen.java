package soundcontrol.anchor;

import soundcontrol.AnchorWorldContext;
import soundcontrol.Compat;
import soundcontrol.SoundConfig;
import soundcontrol.gui.SoundControlScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class SoundAnchorScreen extends Screen {
    static final int LIST_TOP = 32;
    static final int ROW_HEIGHT = 54;

    private final Screen parent;
    private final String worldKey = AnchorWorldContext.currentKey();
    AnchorListWidget anchorList;
    private Button createButton;

    public SoundAnchorScreen(Screen parent) {
        super(Component.translatable("text.soundcontrol.anchors.title"));
        this.parent = parent;
    }

    private int listBottom() {
        return this.height - (SoundConfig.getLegacyAnchorCount() > 0 ? 80 : 56);
    }

    @Override
    protected void init() {
        this.anchorList = new AnchorListWidget(this.minecraft, this.width, listBottom() - LIST_TOP, LIST_TOP, ROW_HEIGHT);
        this.addRenderableWidget(this.anchorList);

        this.createButton = this.addRenderableWidget(Button.builder(Component.translatable("text.soundcontrol.anchors.create"), button -> {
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
        }).bounds(this.width / 2 - 100, this.height - 50, 200, 20).build());

        if (SoundConfig.getLegacyAnchorCount() > 0) {
            this.addRenderableWidget(Button.builder(
                    Component.translatable("text.soundcontrol.anchors.import_legacy", SoundConfig.getLegacyAnchorCount()), b -> {
                        SoundConfig.importLegacyAnchors();
                        Compat.setScreen(new SoundAnchorScreen(this.parent));
                    }).bounds(this.width / 2 - 140, this.height - 74, 280, 20).build());
        }

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                .bounds(this.width / 2 - 100, this.height - 26, 200, 20).build());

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
    public void extractBackground(GuiGraphicsExtractor context) { int mouseX = context.mouseX(), mouseY = context.mouseY(); float delta = context.partialTicks();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) { int mouseX = context.mouseX(), mouseY = context.mouseY(); float delta = context.partialTicks();
        context.fill(0, 0, this.width, this.height, SoundControlScreen.BACKDROP);
        context.fill(0, LIST_TOP, this.width, listBottom(), SoundControlScreen.LIST_PANEL);
        super.extractRenderState(context);
        context.centeredText(this.font, this.title, this.width / 2, 6, 0xFFFFFFFF);
        context.centeredText(this.font, Component.translatable("text.soundcontrol.anchors.subtitle"), this.width / 2, 18, 0xFFA0A0A0);
        Compat.icon(context, Compat.ICON_PLUS, this.createButton.getX() + 4, this.createButton.getY() + 2);
        if (this.anchorList.children().isEmpty()) {
            int mid = (LIST_TOP + listBottom()) / 2;
            context.centeredText(this.font, Component.translatable("text.soundcontrol.anchors.empty"), this.width / 2, mid - 8, 0xFFCCCCCC);
            context.centeredText(this.font, Component.translatable("text.soundcontrol.anchors.empty_hint"), this.width / 2, mid + 6, 0xFF888888);
        }
    }

    @Override public void tick() {
        super.tick();
        if (!java.util.Objects.equals(worldKey, AnchorWorldContext.currentKey())) Compat.setScreen(null);
    }

    @Override public void onClose() { SoundConfig.flush(); Compat.setScreen(this.parent); }
    @Override public boolean isPauseScreen() { return false; }

    static class AnchorListWidget extends ContainerObjectSelectionList<AnchorEntry> {
        AnchorListWidget(Minecraft client, int width, int height, int y, int itemHeight) {
            super(client, width, height, y, itemHeight);
        }
        @Override public int getRowWidth() { return Math.min(330, this.width - 24); }
        @Override public int getRowLeft() { return this.getX() + (this.width - getRowWidth() - 10) / 2; }
        @Override protected int scrollBarX() { return getRowLeft() + getRowWidth() + 4; }
        @Override protected void extractListBackground(GuiGraphicsExtractor context) {}
        @Override protected void extractListSeparators(GuiGraphicsExtractor context) {}
        void clear() { this.clearEntries(); }
        void add(AnchorEntry entry) { this.addEntry(entry); }
    }

    static class AnchorEntry extends ContainerObjectSelectionList.Entry<AnchorEntry> {
        private final SoundAnchor anchor;
        private final SoundAnchorScreen parentScreen;
        private final Button powerButton;
        private final EditBox nameBox;
        private final Button eyeButton;
        private final Button shapeButton;
        private final Button moveButton;
        private final Button deleteButton;
        private final Button soundsButton;
        private final EditBox radiusBox;
        private final EditBox wBox;
        private final EditBox hBox;
        private final EditBox dBox;
        private long deleteArmedAt;

        AnchorEntry(SoundAnchor anchor, SoundAnchorScreen parentScreen) {
            this.anchor = anchor;
            this.parentScreen = parentScreen;
            var font = Minecraft.getInstance().font;

            this.powerButton = iconButton(b -> {
                this.anchor.setEnabled(!this.anchor.isEnabled());
                SoundConfig.saveSettings();
            });

            this.nameBox = new EditBox(font, 0, 0, 120, 16, Component.translatable("text.soundcontrol.anchors.name"));
            this.nameBox.setMaxLength(48);
            this.nameBox.setValue(anchor.getName());
            this.nameBox.setResponder(name -> { this.anchor.setName(name); SoundConfig.saveSettings(); });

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
            this.moveButton.setTooltip(Tooltip.create(Component.translatable("text.soundcontrol.anchors.tip.move")));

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

            this.soundsButton = Button.builder(Component.literal(""),
                b -> Compat.setScreen(new SoundAnchorEditScreen(parentScreen, this.anchor)))
                .bounds(0, 0, 96, 20)
                .tooltip(Tooltip.create(Component.translatable("text.soundcontrol.anchors.tip.sounds")))
                .build();

            this.radiusBox = sizeBox(font, anchor.getRadius(), this.anchor::setRadius);
            this.wBox = sizeBox(font, anchor.getBoxW(), this.anchor::setBoxW);
            this.hBox = sizeBox(font, anchor.getBoxH(), this.anchor::setBoxH);
            this.dBox = sizeBox(font, anchor.getBoxD(), this.anchor::setBoxD);
            updateShapeFields();
        }

        private static Button iconButton(Button.OnPress onPress) {
            return Button.builder(Component.literal(""), onPress).bounds(0, 0, 20, 20).build();
        }

        private boolean isBox() {
            return "box".equals(this.anchor.getShapeMode());
        }

        private static EditBox sizeBox(net.minecraft.client.gui.Font font, int value, java.util.function.IntConsumer setter) {
            EditBox box = new EditBox(font, 0, 0, 32, 16, Component.literal(""));
            box.setMaxLength(3);
            box.setValue(String.valueOf(value));
            box.setResponder(text -> {
                try {
                    int v = Integer.parseInt(text.trim());
                    if (v >= 1 && v <= 999) { setter.accept(v); SoundConfig.saveSettings(); }
                } catch (NumberFormatException ignored) {}
            });
            return box;
        }

        private void updateShapeFields() {
            boolean box = isBox();
            this.radiusBox.setVisible(!box); this.radiusBox.active = !box;
            this.wBox.setVisible(box); this.wBox.active = box;
            this.hBox.setVisible(box); this.hBox.active = box;
            this.dBox.setVisible(box); this.dBox.active = box;
            if (box) this.radiusBox.setFocused(false);
            else { this.wBox.setFocused(false); this.hBox.setFocused(false); this.dBox.setFocused(false); }
        }

        private static void place(net.minecraft.client.gui.components.AbstractWidget widget, int x, int y) {
            widget.setX(x);
            widget.setY(y);
        }

        private String distanceText() {
            double[] pos = Compat.playerPos();
            if (pos == null) return "";
            if (!this.anchor.isInDimension(Compat.dimensionKey())) {
                return Component.translatable("text.soundcontrol.anchors.other_dim").getString();
            }
            double dx = pos[0] - this.anchor.getX(), dy = pos[1] - this.anchor.getY(), dz = pos[2] - this.anchor.getZ();
            long meters = Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
            return Component.translatable("text.soundcontrol.anchors.distance", meters).getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor context, boolean hovered) { int mouseX = context.mouseX(), mouseY = context.mouseY(); float tickDelta = context.partialTicks();
            int x = this.getContentX();
            int y = this.getContentY();
            var font = Minecraft.getInstance().font;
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

            this.powerButton.setTooltip(Tooltip.create(Component.translatable(on ? "text.soundcontrol.anchors.tip.enabled" : "text.soundcontrol.anchors.tip.disabled")));
            this.eyeButton.setTooltip(Tooltip.create(Component.translatable(this.anchor.isShowRadius() ? "text.soundcontrol.anchors.tip.visible" : "text.soundcontrol.anchors.tip.hidden")));
            this.shapeButton.setTooltip(Tooltip.create(Component.translatable(isBox() ? "text.soundcontrol.anchors.tip.box" : "text.soundcontrol.anchors.tip.sphere")));
            this.deleteButton.setTooltip(Tooltip.create(Component.translatable(armed ? "text.soundcontrol.anchors.tip.delete_confirm" : "text.soundcontrol.anchors.tip.delete")));
            this.soundsButton.setMessage(Component.translatable("text.soundcontrol.anchors.sounds", this.anchor.getSoundOverrides().size()));

            for (Button b : List.of(this.powerButton, this.eyeButton, this.shapeButton, this.moveButton, this.deleteButton)) {
                b.extractRenderState(context);
            }
            Compat.icon(context, on ? Compat.ICON_POWER_ON : Compat.ICON_POWER_OFF, this.powerButton.getX() + 2, this.powerButton.getY() + 2);
            Compat.icon(context, this.anchor.isShowRadius() ? Compat.ICON_EYE : Compat.ICON_EYE_OFF, this.eyeButton.getX() + 2, this.eyeButton.getY() + 2);
            Compat.icon(context, isBox() ? Compat.ICON_BOX : Compat.ICON_SPHERE, this.shapeButton.getX() + 2, this.shapeButton.getY() + 2);
            Compat.icon(context, Compat.ICON_PIN, this.moveButton.getX() + 2, this.moveButton.getY() + 2);
            Compat.icon(context, armed ? Compat.ICON_CONFIRM : Compat.ICON_TRASH, this.deleteButton.getX() + 2, this.deleteButton.getY() + 2);
            this.nameBox.setTextColor(on ? 0xFFE0E0E0 : 0xFF707070);
            this.nameBox.extractRenderState(context);

            int line = y + 27;
            int label = 0xFFA0A0A0;
            int cx = x + 6;
            if (isBox()) {
                for (Object[] part : new Object[][]{{"text.soundcontrol.anchors.size_w", this.wBox}, {"text.soundcontrol.anchors.size_h", this.hBox}, {"text.soundcontrol.anchors.size_d", this.dBox}}) {
                    String text = Component.translatable((String) part[0]).getString();
                    context.text(font, text, cx, line + 4, label);
                    cx += font.width(text) + 3;
                    EditBox box = (EditBox) part[1];
                    place(box, cx, line);
                    box.extractRenderState(context);
                    cx += 32 + 7;
                }
            } else {
                String text = Component.translatable("text.soundcontrol.anchors.radius").getString();
                context.text(font, text, cx, line + 4, label);
                cx += font.width(text) + 4;
                place(this.radiusBox, cx, line);
                this.radiusBox.extractRenderState(context);
                cx += 32 + 4;
                String unit = Component.translatable("text.soundcontrol.anchors.blocks").getString();
                context.text(font, unit, cx, line + 4, label);
                cx += font.width(unit) + 8;
            }

            place(this.soundsButton, right - 96, line - 2);
            this.soundsButton.extractRenderState(context);
            Compat.icon(context, Compat.ICON_NOTE, this.soundsButton.getX() + 3, this.soundsButton.getY() + 2);

            String distance = distanceText();
            int room = this.soundsButton.getX() - 6 - cx;
            if (!distance.isEmpty() && room > 20) {
                context.text(font, font.plainSubstrByWidth(distance, room), cx, line + 4, 0xFF808080);
            }
        }

        @Override
        public List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children() {
            List<net.minecraft.client.gui.components.events.GuiEventListener> list = new ArrayList<>(List.of(
                this.powerButton, this.nameBox, this.eyeButton, this.shapeButton, this.moveButton, this.deleteButton, this.soundsButton));
            if (isBox()) { list.add(this.wBox); list.add(this.hBox); list.add(this.dBox); }
            else list.add(this.radiusBox);
            return list;
        }

        @Override
        public List<? extends net.minecraft.client.gui.narration.NarratableEntry> narratables() {
            List<net.minecraft.client.gui.narration.NarratableEntry> list = new ArrayList<>(List.of(
                this.powerButton, this.nameBox, this.eyeButton, this.shapeButton, this.moveButton, this.deleteButton, this.soundsButton));
            if (isBox()) { list.add(this.wBox); list.add(this.hBox); list.add(this.dBox); }
            else list.add(this.radiusBox);
            return list;
        }
    }
}
