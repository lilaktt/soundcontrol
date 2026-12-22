package soundcontrol.anchor;

import soundcontrol.AnchorWorldContext;
import soundcontrol.Compat;
import soundcontrol.SoundConfig;
import soundcontrol.gui.AllSoundsPickerScreen;
import soundcontrol.gui.SoundControlScreen;
import soundcontrol.gui.SoundListWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.*;

public class SoundAnchorEditScreen extends Screen {
    private final Screen parent;
    private final String worldKey = AnchorWorldContext.currentKey();
    private final SoundAnchor anchor;
    EditBox searchBox;
    AnchorSoundList soundList;
    private String searchQuery = "";

    public SoundAnchorEditScreen(Screen parent, SoundAnchor anchor) {
        super(Component.translatable("text.soundcontrol.anchors.edit_title", anchor.getName()));
        this.parent = parent;
        this.anchor = anchor;
    }

    @Override
    protected void init() {
        this.searchBox = new EditBox(this.font, this.width / 2 - 90, 29, 180, 16, Component.translatable("text.soundcontrol.anchors.search"));
        this.searchBox.setMaxLength(256);
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(query -> { this.searchQuery = query; loadSounds(); });
        this.addRenderableWidget(this.searchBox);

        this.soundList = new AnchorSoundList(this.minecraft, this.width, this.height - 98, 50, 25);
        this.addRenderableWidget(this.soundList);

        int footerWidth = Math.min(460, this.width - 20), footerX = (this.width - footerWidth) / 2, buttonWidth = (footerWidth - 16) / 5;
        this.addRenderableWidget(Button.builder(Component.translatable("text.soundcontrol.anchors.global"),
            button -> Compat.setScreen(new AllSoundsPickerScreen(this, this.anchor, AllSoundsPickerScreen.Source.GLOBAL)))
            .bounds(footerX, this.height - 42, buttonWidth, 20)
            .tooltip(Tooltip.create(Component.translatable("text.soundcontrol.anchors.tip.global"))).build());
        this.addRenderableWidget(Button.builder(Component.translatable("text.soundcontrol.anchors.recent"),
            button -> Compat.setScreen(new AllSoundsPickerScreen(this, this.anchor, AllSoundsPickerScreen.Source.RECENT)))
            .bounds(footerX + buttonWidth + 4, this.height - 42, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("text.soundcontrol.anchors.browse"),
            button -> Compat.setScreen(new AllSoundsPickerScreen(this, this.anchor, AllSoundsPickerScreen.Source.ALL)))
            .bounds(footerX + 2 * (buttonWidth + 4), this.height - 42, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("text.soundcontrol.anchors.clear"), button -> {
            this.anchor.getSoundOverrides().clear();
            SoundConfig.saveSettings();
            loadSounds();
        }).bounds(footerX + 3 * (buttonWidth + 4), this.height - 42, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
            .bounds(footerX + 4 * (buttonWidth + 4), this.height - 42, buttonWidth, 20).build());

        loadSounds();
    }

    public void loadSounds() {
        if (this.soundList == null) return;
        this.soundList.clear();
        this.soundList.longest = 0;
        String lowerQuery = this.searchQuery.toLowerCase(Locale.ROOT);
        List<String> ids = new ArrayList<>(this.anchor.getSoundOverrides().keySet());
        Collections.sort(ids);
        for (String id : ids) {
            this.soundList.longest = Math.max(this.soundList.longest, this.font.width(SoundListWidget.displayName(id)));
            if (SoundListWidget.matches(id, lowerQuery)) this.soundList.add(new AnchorSoundEntry(id, this.anchor, this));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) { int mouseX = context.mouseX(), mouseY = context.mouseY(); float delta = context.partialTicks();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) { int mouseX = context.mouseX(), mouseY = context.mouseY(); float delta = context.partialTicks();
        context.fill(0, 0, this.width, this.height, SoundControlScreen.BACKDROP);
        context.fill(0, 50, this.width, this.height - 48, SoundControlScreen.LIST_PANEL);
        super.extractRenderState(context);
        context.centeredText(this.font, this.title, this.width / 2, 5, 0xFFFFFFFF);
        context.centeredText(this.font, Component.translatable("text.soundcontrol.anchors.edit_hint"), this.width / 2, 16, 0xFFA0A0A0);
        if (this.searchQuery.isEmpty()) {
            context.text(this.font, Component.translatable("text.soundcontrol.anchors.search_hint"), this.searchBox.getX() + 4, this.searchBox.getY() + 4, 0xFF6A6F78);
        }
        if (this.soundList.children().isEmpty()) {
            context.centeredText(this.font, Component.translatable("text.soundcontrol.anchors.no_sounds"), this.width / 2, this.height / 2, 0xFF888888);
        }
    }

    @Override public void tick() {
        super.tick();
        if (!java.util.Objects.equals(worldKey, AnchorWorldContext.currentKey())) Compat.setScreen(null);
    }

    @Override public void onClose() { SoundConfig.flush(); Compat.setScreen(this.parent); }
    @Override public boolean isPauseScreen() { return false; }

    static class AnchorSoundList extends ContainerObjectSelectionList<AnchorSoundEntry> {
        AnchorSoundList(Minecraft client, int width, int height, int y, int itemHeight) {
            super(client, width, height, y, itemHeight);
        }
        int longest;
        @Override public int getRowWidth() { return SoundListWidget.fitRow(this.width, this.longest + 194, 360); }
        @Override protected int scrollBarX() { return this.getRowLeft() + getRowWidth() + 4; }
        @Override protected void extractListBackground(GuiGraphicsExtractor context) {}
        @Override protected void extractListSeparators(GuiGraphicsExtractor context) {}
        void clear() { this.clearEntries(); }
        void add(AnchorSoundEntry entry) { this.addEntry(entry); }
    }

    static class AnchorSoundEntry extends ContainerObjectSelectionList.Entry<AnchorSoundEntry> {
        private final String soundId;
        private final SoundAnchorEditScreen parentScreen;
        private final Button muteButton;
        private final Button removeButton;
        private final VolumeSlider slider;

        AnchorSoundEntry(String soundId, SoundAnchor anchor, SoundAnchorEditScreen parentScreen) {
            this.soundId = soundId;
            this.parentScreen = parentScreen;
            SoundConfig.SoundSettings s = anchor.getSoundOverrides().getOrDefault(soundId, new SoundConfig.SoundSettings());

            this.muteButton = Button.builder(Component.translatable(s.muted ? "text.soundcontrol.button.unmute" : "text.soundcontrol.button.mute"), b -> {
                SoundConfig.SoundSettings ss = anchor.getSoundOverrides().computeIfAbsent(soundId, k -> new SoundConfig.SoundSettings());
                ss.muted = !ss.muted;
                b.setMessage(Component.translatable(ss.muted ? "text.soundcontrol.button.unmute" : "text.soundcontrol.button.mute"));
                SoundConfig.saveSettings();
            }).bounds(0, 0, 50, 20).build();

            this.slider = new VolumeSlider(0, 0, 100, 20, s.volume, soundId, anchor);

            this.removeButton = Button.builder(Component.literal("✕"), b -> {
                anchor.getSoundOverrides().remove(soundId);
                SoundConfig.saveSettings();
                parentScreen.loadSounds();
            }).bounds(0, 0, 20, 20)
              .tooltip(Tooltip.create(Component.translatable("text.soundcontrol.anchors.remove")))
              .build();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor context, boolean hovered) { int mouseX = context.mouseX(), mouseY = context.mouseY(); float tickDelta = context.partialTicks();
            int x = this.getContentX();
            int y = this.getContentY();
            var font = Minecraft.getInstance().font;
            int controlX = x + this.parentScreen.soundList.getRowWidth() - 182;
            int maxW = Math.max(20, controlX - x - 5);
            context.text(font, SoundListWidget.fitName(this.soundId, maxW), x + 2, y + 6, this.soundId.startsWith("#global:") ? 0xFFFFAA00 : 0xFFFFFFFF);
            this.muteButton.setX(controlX); this.muteButton.setY(y);
            this.muteButton.extractRenderState(context);
            this.slider.setX(controlX + 55); this.slider.setY(y);
            this.slider.extractRenderState(context);
            this.removeButton.setX(controlX + 160); this.removeButton.setY(y);
            this.removeButton.extractRenderState(context);
        }

        @Override public List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children() { return List.of(this.muteButton, this.slider, this.removeButton); }
        @Override public List<? extends net.minecraft.client.gui.narration.NarratableEntry> narratables() { return List.of(this.muteButton, this.slider, this.removeButton); }
    }

    static class VolumeSlider extends AbstractSliderButton {
        private final String soundId;
        private final SoundAnchor anchor;

        VolumeSlider(int x, int y, int w, int h, float volume, String soundId, SoundAnchor anchor) {
            super(x, y, w, h, Component.translatable("text.soundcontrol.slider.volume", Math.round(volume * 100)),
                Float.isFinite(volume) ? Math.max(0.0, Math.min(1.0, volume / 2.0)) : 0.5);
            this.soundId = soundId;
            this.anchor = anchor;
        }

        @Override protected void updateMessage() {
            this.setMessage(Component.translatable("text.soundcontrol.slider.volume", (int) Math.round(this.value * 200)));
        }

        @Override protected void applyValue() {
            SoundConfig.SoundSettings s = this.anchor.getSoundOverrides().computeIfAbsent(this.soundId, k -> new SoundConfig.SoundSettings());
            s.volume = (float) (this.value * 2.0);
            SoundConfig.saveSettings();
        }
    }
}
