package com.mutesmod.gui;

import com.mutesmod.Config;
import com.mutesmod.MutesMod;
import com.mutesmod.voice.Recorder;
import com.mutesmod.voice.Voice;
import com.mutesmod.voice.WhisperClient;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SettingsScreen extends GuiScreen {
    private static final float WIDTH = 380, HEIGHT = 316, PADDING = 18;
    private static final float FIRST_ROW = 46, ROW_HEIGHT = 27, FIELD_HEIGHT = 21, CONTROL_X = 128;
    private static final float CONTROL_WIDTH = WIDTH - PADDING - CONTROL_X;
    private static final float RADIUS = 6, TEXT_SIZE = 10;
    private static final float ITEM_HEIGHT = 20;
    private static final int VISIBLE_ITEMS = 6;

    private static final String[] LABELS = {"Microphone", "Talk key", "Key mode", "When done",
            "Chat prefix", "Language", "Vocabulary", "Whisper server"};
    private static final int MIC = 0, KEY = 1, MODE = 2, OUTPUT = 3, PREFIX = 4, LANGUAGE = 5, VOCABULARY = 6, SERVER = 7;

    private static final String[][] LANGUAGES = {{"auto", "Detect automatically"}, {"en", "English"},
            {"ar", "Arabic"}, {"zh", "Chinese"}, {"cs", "Czech"}, {"da", "Danish"}, {"nl", "Dutch"}, {"fi", "Finnish"},
            {"fr", "French"}, {"de", "German"}, {"el", "Greek"}, {"hi", "Hindi"}, {"hu", "Hungarian"},
            {"id", "Indonesian"}, {"it", "Italian"}, {"ja", "Japanese"}, {"ko", "Korean"}, {"no", "Norwegian"},
            {"pl", "Polish"}, {"pt", "Portuguese"}, {"ro", "Romanian"}, {"ru", "Russian"}, {"es", "Spanish"},
            {"sv", "Swedish"}, {"tl", "Tagalog"}, {"th", "Thai"}, {"tr", "Turkish"}, {"uk", "Ukrainian"},
            {"vi", "Vietnamese"}};

    private final Config config = MutesMod.config;
    private final Voice voice = MutesMod.voice;

    private Field prefix, vocabulary, server;
    private float left, top, cursorX, cursorY;
    private long openedAt;

    private volatile List<String> microphones = new ArrayList<>();
    private boolean bindingKey;

    private int dropdown = -1; // which row is open
    private int dropdownScroll;

    private volatile Boolean online; // null = still checking
    private volatile String checkedServer;
    private long checkAt;

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        if (prefix != null) return; // window was just resized
        openedAt = System.currentTimeMillis();
        prefix = new Field(config.prefix, "None, or e.g. /pc", 30);
        vocabulary = new Field(config.vocabulary, "Words Whisper should know", 400);
        server = new Field(config.server, Config.DEFAULT_SERVER, 200);
        new Thread(() -> microphones = Recorder.microphones()).start();
        checkServer();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (voice.isTest()) voice.cancel();
        config.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        if (checkAt != 0 && System.currentTimeMillis() >= checkAt) checkServer();
    }

    private void checkServer() {
        checkAt = 0;
        online = null;
        String address = config.server;
        checkedServer = address;
        Thread thread = new Thread(() -> {
            boolean result = WhisperClient.isOnline(address);
            if (address.equals(checkedServer)) online = result;
        });
        thread.setDaemon(true);
        thread.start();
    }

    private void layout() {
        left = Ui.snap((Ui.width - WIDTH) / 2);
        top = Ui.snap((Ui.height - HEIGHT) / 2);
    }

    private boolean over(float x, float y, float w, float h) {
        return cursorX >= x && cursorX < x + w && cursorY >= y && cursorY < y + h;
    }

    private float rowY(int row) {
        return top + FIRST_ROW + row * ROW_HEIGHT;
    }

    private boolean overRow(int row) {
        return over(left + CONTROL_X, rowY(row), CONTROL_WIDTH, FIELD_HEIGHT);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Ui.begin(WIDTH + 20, HEIGHT + 14);
        float fade = Math.min(1, (System.currentTimeMillis() - openedAt) / 120F);
        Ui.alpha = fade;
        layout();
        cursorX = Mouse.getX() / Ui.scale;
        cursorY = Ui.height - Mouse.getY() / Ui.scale;
        boolean listOpen = dropdown != -1;
        if (listOpen) cursorX = -cursorX - 10000; // so stuff under the dropdown doesn't hover

        Ui.rect(0, 0, Ui.width, Ui.height, 0, 0x78000000);
        Ui.shadow(left, top + 6, WIDTH, HEIGHT, 12, 22, 0x70000000);
        Ui.rect(left, top, WIDTH, HEIGHT, 12, Ui.PANEL);

        Ui.text("MutesMod", left + PADDING, top + 24, 14, true, Ui.TEXT);
        drawStatus();

        for (int i = 0; i < LABELS.length; i++) {
            Ui.text(LABELS[i], left + PADDING, rowY(i) + FIELD_HEIGHT / 2, TEXT_SIZE, false, Ui.MUTED);
        }
        drawSelect(MIC, config.microphone.isEmpty() ? "System default" : config.microphone);
        drawKey();
        drawSwitch(MODE, "Hold", "Toggle", config.toggle);
        drawSwitch(OUTPUT, "Edit first", "Send right away", config.autoSend);
        prefix.draw(PREFIX);
        drawSelect(LANGUAGE, languageName());
        vocabulary.draw(VOCABULARY);
        server.draw(SERVER);
        drawTest();

        if (listOpen) {
            cursorX = -(cursorX + 10000);
            drawDropdown();
        }
        Ui.end();
    }

    private void drawStatus() {
        String text = online == null ? "Checking server" : online ? "Server connected" : "Server offline";
        int color = online == null ? Ui.MUTED : online ? Ui.GREEN : Ui.RED;
        float w = Ui.textWidth(text, 9, false);
        float x = left + WIDTH - PADDING - w;
        Ui.dot(x - 8, top + 24, 2.5F, color);
        Ui.text(text, x, top + 24, 9, false, Ui.MUTED);
    }

    private void drawField(int row, boolean active) {
        float x = left + CONTROL_X, y = rowY(row);
        Ui.rect(x, y, CONTROL_WIDTH, FIELD_HEIGHT, RADIUS, overRow(row) || active ? Ui.FIELD_HOVER : Ui.FIELD);
        if (active) Ui.outline(x, y, CONTROL_WIDTH, FIELD_HEIGHT, RADIUS, 0xFF6C6F7A);
    }

    private void drawSelect(int row, String value) {
        drawField(row, dropdown == row);
        float x = left + CONTROL_X, cy = rowY(row) + FIELD_HEIGHT / 2;
        Ui.text(Ui.fit(value, CONTROL_WIDTH - 34, TEXT_SIZE, false), x + 9, cy, TEXT_SIZE, false, Ui.TEXT);
        Ui.text("▾", x + CONTROL_WIDTH - 18, cy, TEXT_SIZE, false, Ui.MUTED);
    }

    private void drawKey() {
        drawField(KEY, bindingKey);
        int code = MutesMod.TALK.getKeyCode();
        String text = bindingKey ? "Press a key, or Esc to clear" : code == 0 ? "Not set" : GameSettings.getKeyDisplayString(code);
        Ui.text(text, left + CONTROL_X + 9, rowY(KEY) + FIELD_HEIGHT / 2, TEXT_SIZE, false, bindingKey || code == 0 ? Ui.MUTED : Ui.TEXT);
    }

    private void drawSwitch(int row, String a, String b, boolean second) {
        float x = left + CONTROL_X, y = rowY(row), half = CONTROL_WIDTH / 2;
        Ui.rect(x, y, CONTROL_WIDTH, FIELD_HEIGHT, RADIUS, Ui.FIELD);
        Ui.rect(x + (second ? half : 0) + 2, y + 2, half - 4, FIELD_HEIGHT - 4, RADIUS - 2, Ui.LIGHT);
        boolean hover = overRow(row);
        boolean hoverSecond = cursorX >= x + half;
        Ui.textCentered(a, x + half / 2, y + FIELD_HEIGHT / 2, TEXT_SIZE, false, !second ? Ui.ON_LIGHT : hover && !hoverSecond ? Ui.TEXT : Ui.MUTED);
        Ui.textCentered(b, x + half * 1.5F, y + FIELD_HEIGHT / 2, TEXT_SIZE, false, second ? Ui.ON_LIGHT : hover && hoverSecond ? Ui.TEXT : Ui.MUTED);
    }

    private float testY() {
        return top + HEIGHT - PADDING - 24;
    }

    private static final float TEST_WIDTH = 92;

    private void drawTest() {
        float x = left + PADDING, y = testY(), cy = y + 12;
        boolean recording = voice.isRecording();
        boolean hover = over(x, y, TEST_WIDTH, 24);
        Ui.rect(x, y, TEST_WIDTH, 24, RADIUS, recording ? Ui.RED : hover ? 0xFFFFFFFF : Ui.LIGHT);
        Ui.textCentered(recording ? "Stop" : "Test mic", x + TEST_WIDTH / 2, cy, TEXT_SIZE, true, Ui.ON_LIGHT);

        float textX = left + CONTROL_X;
        String result = voice.testResult();
        if (recording) {
            Ui.wave(voice.recorder(), textX, cy, 58, 18, Ui.TEXT);
        } else if (voice.isTranscribing()) {
            Ui.busy(textX, cy, Ui.TEXT);
            Ui.text("Transcribing", textX + 24, cy, TEXT_SIZE, false, Ui.MUTED);
        } else if (result != null) {
            drawWrapped(result, textX, cy, CONTROL_WIDTH);
        } else {
            Ui.text("Say something and see what Whisper hears", textX, cy, TEXT_SIZE, false, Ui.MUTED);
        }
    }

    private static void drawWrapped(String s, float x, float cy, float w) {
        if (Ui.textWidth(s, TEXT_SIZE, false) <= w) {
            Ui.text(s, x, cy, TEXT_SIZE, false, Ui.TEXT);
            return;
        }
        int cut = s.length();
        while (cut > 1 && Ui.textWidth(s.substring(0, cut), 9, false) > w) {
            int space = s.lastIndexOf(' ', cut - 1);
            cut = space > 0 ? space : cut - 1;
        }
        Ui.text(s.substring(0, cut), x, cy - 6, 9, false, Ui.TEXT);
        Ui.text(Ui.fit(s.substring(cut).trim(), w, 9, false), x, cy + 6, 9, false, Ui.TEXT);
    }

    private String languageName() {
        for (String[] l : LANGUAGES) if (l[0].equals(config.language)) return l[1];
        return config.language;
    }

    private List<String> dropdownItems() {
        List<String> items = new ArrayList<>();
        if (dropdown == MIC) {
            items.add("System default");
            items.addAll(microphones);
        } else {
            for (String[] l : LANGUAGES) items.add(l[1]);
        }
        return items;
    }

    private float listY() {
        float below = rowY(dropdown) + FIELD_HEIGHT + 3;
        float h = listHeight(dropdownItems().size());
        return below + h <= top + HEIGHT ? below : rowY(dropdown) - 3 - h; // open upwards if there's no room
    }

    private static float listHeight(int items) {
        return Math.min(items, VISIBLE_ITEMS) * ITEM_HEIGHT + 6;
    }

    private int hoveredItem(int count) {
        float x = left + CONTROL_X, y = listY() + 3;
        if (!over(x, y, CONTROL_WIDTH, listHeight(count) - 6)) return -1;
        int i = (int) ((cursorY - y) / ITEM_HEIGHT) + dropdownScroll;
        return i < count ? i : -1;
    }

    private void drawDropdown() {
        List<String> items = dropdownItems();
        String current = dropdown == MIC ? (config.microphone.isEmpty() ? items.get(0) : config.microphone) : languageName();
        float x = left + CONTROL_X, y = listY(), h = listHeight(items.size());
        int hovered = hoveredItem(items.size());

        Ui.shadow(x, y + 3, CONTROL_WIDTH, h, 8, 12, 0x80000000);
        Ui.rect(x, y, CONTROL_WIDTH, h, 8, Ui.FIELD_HOVER);
        Ui.outline(x, y, CONTROL_WIDTH, h, 8, Ui.LINE);
        for (int i = 0; i < Math.min(VISIBLE_ITEMS, items.size()); i++) {
            int index = i + dropdownScroll;
            if (index >= items.size()) break;
            String item = items.get(index);
            float itemY = y + 3 + i * ITEM_HEIGHT;
            if (index == hovered) Ui.rect(x + 3, itemY, CONTROL_WIDTH - 6, ITEM_HEIGHT, 5, 0xFF3A3D44);
            Ui.text(Ui.fit(item, CONTROL_WIDTH - 40, TEXT_SIZE, false), x + 9, itemY + ITEM_HEIGHT / 2, TEXT_SIZE, false, Ui.TEXT);
            if (item.equals(current)) Ui.dot(x + CONTROL_WIDTH - 15, itemY + ITEM_HEIGHT / 2, 2.5F, Ui.TEXT);
        }
        if (items.size() > VISIBLE_ITEMS) {
            float track = h - 12;
            float thumb = track * VISIBLE_ITEMS / items.size();
            float thumbY = y + 6 + (track - thumb) * dropdownScroll / (items.size() - VISIBLE_ITEMS);
            Ui.rect(x + CONTROL_WIDTH - 6, thumbY, 2.5F, thumb, 1.25F, 0xFF5A5D66);
        }
    }

    private void openDropdown(int row) {
        dropdown = row;
        dropdownScroll = 0;
        if (row == LANGUAGE) {
            int selected = dropdownItems().indexOf(languageName());
            scrollDropdown(selected - VISIBLE_ITEMS / 2);
        }
    }

    private void scrollDropdown(int by) {
        int max = Math.max(0, dropdownItems().size() - VISIBLE_ITEMS);
        dropdownScroll = Math.max(0, Math.min(max, dropdownScroll + by));
    }

    @Override
    public void handleMouseInput() throws IOException {
        cursorX = Mouse.getEventX() / Ui.scale;
        cursorY = Ui.height - Mouse.getEventY() / Ui.scale;
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && dropdown != -1) scrollDropdown(wheel > 0 ? -1 : 1);
        super.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (bindingKey) {
            bindingKey = false;
            if (button > 1) setTalkKey(button - 100); // side buttons only
            return;
        }
        if (button != 0) return;

        if (dropdown != -1) {
            int item = hoveredItem(dropdownItems().size());
            if (item >= 0) {
                if (dropdown == MIC) config.microphone = item == 0 ? "" : dropdownItems().get(item);
                else config.language = LANGUAGES[item][0];
                dropdown = -1;
            } else if (!over(left + CONTROL_X, listY(), CONTROL_WIDTH, listHeight(dropdownItems().size()))) {
                dropdown = -1;
            }
            return;
        }

        for (Field field : Arrays.asList(prefix, vocabulary, server)) field.input.setFocused(false);
        boolean secondHalf = cursorX >= left + CONTROL_X + CONTROL_WIDTH / 2;
        if (overRow(MIC)) openDropdown(MIC);
        else if (overRow(KEY)) bindingKey = true;
        else if (overRow(MODE)) config.toggle = secondHalf;
        else if (overRow(OUTPUT)) config.autoSend = secondHalf;
        else if (overRow(PREFIX)) prefix.click();
        else if (overRow(LANGUAGE)) openDropdown(LANGUAGE);
        else if (overRow(VOCABULARY)) vocabulary.click();
        else if (overRow(SERVER)) server.click();
        else if (over(left + PADDING, testY(), TEST_WIDTH, 24)) {
            if (voice.isRecording()) voice.stop();
            else voice.start(true);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (bindingKey) {
            bindingKey = false;
            setTalkKey(keyCode == Keyboard.KEY_ESCAPE ? Keyboard.KEY_NONE : keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (dropdown != -1) dropdown = -1;
            else mc.displayGuiScreen(null);
            return;
        }
        if (prefix.type(typedChar, keyCode)) config.prefix = prefix.input.getText();
        if (vocabulary.type(typedChar, keyCode)) config.vocabulary = vocabulary.input.getText();
        if (server.type(typedChar, keyCode) && !server.input.getText().equals(config.server)) {
            config.server = server.input.getText();
            checkAt = System.currentTimeMillis() + 600;
        }
    }

    private void setTalkKey(int code) {
        mc.gameSettings.setOptionKeyBinding(MutesMod.TALK, code);
        KeyBinding.resetKeyBindingArrayAndHash();
    }

    // uses minecraft's text field for typing but draws it ourselves
    private class Field {
        final GuiTextField input;
        final String placeholder;
        float scroll;

        Field(String text, String placeholder, int maxLength) {
            this.placeholder = placeholder;
            input = new GuiTextField(0, SettingsScreen.this.fontRendererObj, 0, 0, 10000, 20);
            input.setMaxStringLength(maxLength);
            input.setText(text);
        }

        void click() {
            input.setFocused(true);
            String text = input.getText();
            float target = cursorX - (left + CONTROL_X + 9) + scroll;
            int i = 0;
            while (i < text.length() && (offsetOf(i) + offsetOf(i + 1)) / 2 < target) i++;
            input.setCursorPosition(i);
        }

        boolean type(char c, int key) {
            return input.textboxKeyTyped(c, key);
        }

        private float offsetOf(int index) {
            return Ui.textWidth(input.getText().substring(0, index), TEXT_SIZE, false);
        }

        void draw(int row) {
            drawField(row, input.isFocused());
            float fx = left + CONTROL_X + 9, y = rowY(row), room = CONTROL_WIDTH - 18;
            String text = input.getText();
            float cursor = offsetOf(input.getCursorPosition());
            if (!input.isFocused()) scroll = 0;
            else if (cursor - scroll > room - 1) scroll = cursor - room + 1;
            else if (cursor < scroll) scroll = cursor;

            Ui.clip(fx - 1, y, room + 2, FIELD_HEIGHT);
            if (text.isEmpty() && !input.isFocused()) {
                Ui.text(placeholder, fx, y + FIELD_HEIGHT / 2, TEXT_SIZE, false, 0xFF6C6F7A);
            }
            int from = Math.min(input.getCursorPosition(), input.getSelectionEnd());
            int to = Math.max(input.getCursorPosition(), input.getSelectionEnd());
            if (input.isFocused() && from != to) {
                Ui.rect(fx - scroll + offsetOf(from), y + 4, offsetOf(to) - offsetOf(from), FIELD_HEIGHT - 8, 2, 0xFF4A4E5A);
            }
            Ui.text(text, fx - scroll, y + FIELD_HEIGHT / 2, TEXT_SIZE, false, Ui.TEXT);
            if (input.isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
                Ui.rect(Ui.snap(fx - scroll + cursor), y + 5, 1, FIELD_HEIGHT - 10, 0, Ui.TEXT);
            }
            Ui.unclip();
        }
    }
}
