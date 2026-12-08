package dev.vector;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class VectorScreen extends Screen {
    private enum Tab { OVERVIEW, VOICE, AI, MODULES, SETTINGS }
    private Tab tab = Tab.OVERVIEW;

    private int panelX, panelY, panelWidth, panelHeight;
    private String keyDraft = "";
    private String modelDraft = "";
    private boolean keyFocused;
    private boolean modelFocused;
    private int moduleY;

    public VectorScreen() {
        super(Text.literal("V.E.C.T.O.R."));
        modelDraft = VectorConfig.aiModel == null ? "" : VectorConfig.aiModel;
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        panelWidth = Math.min(570, width - 20);
        panelHeight = Math.min(360, height - 20);
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;

        // Brighter graphite surface with clear contrast and no keyboard-hint footer.
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF22D3B4B);
        context.fill(panelX, panelY, panelX + panelWidth, panelY + 3, 0xFF42C9F5);
        context.fill(panelX, panelY + 3, panelX + 126, panelY + panelHeight, 0xFF3A4B5D);
        context.fill(panelX + 126, panelY + 3, panelX + 127, panelY + panelHeight, 0xFF536B7D);

        context.drawText(textRenderer, Text.literal("V.E.C.T.O.R."), panelX + 16, panelY + 16, 0xFFFFFFFF, false);
        context.drawText(textRenderer, Text.literal("VOICE ASSISTANT  /  CONTROL CENTER"), panelX + 16, panelY + 31, 0xFFB9D2E3, false);

        drawTab(context, "ОБЗОР", Tab.OVERVIEW, 0);
        drawTab(context, "ГОЛОС", Tab.VOICE, 1);
        drawTab(context, "ИСКУССТВЕННЫЙ ИНТЕЛЛЕКТ", Tab.AI, 2);
        drawTab(context, "МОДУЛИ", Tab.MODULES, 3);
        drawTab(context, "НАСТРОЙКИ", Tab.SETTINGS, 4);

        int x = panelX + 145;
        int y = panelY + 64;
        context.drawText(textRenderer, Text.literal(tabTitle()), x, y, 0xFFFFFFFF, false);
        context.fill(x, y + 15, panelX + panelWidth - 18, y + 16, 0xFF718A9B);

        switch (tab) {
            case OVERVIEW -> renderOverview(context, x, y + 30);
            case VOICE -> renderVoice(context, x, y + 30);
            case AI -> renderAI(context, x, y + 30);
            case MODULES -> renderModules(context, x, y + 30);
            case SETTINGS -> renderSettings(context, x, y + 30);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    private void drawTab(DrawContext context, String label, Tab target, int index) {
        int y = panelY + 66 + index * 39;
        boolean selected = tab == target;
        if (selected) {
            context.fill(panelX + 8, y - 6, panelX + 118, y + 22, 0xFF526D80);
            context.fill(panelX + 8, y - 6, panelX + 11, y + 22, 0xFF62D7FF);
        }
        context.drawText(textRenderer, Text.literal(label), panelX + 18, y + 3,
                selected ? 0xFFFFFFFF : 0xFFD0DFE9, false);
    }

    private void renderOverview(DrawContext c, int x, int y) {
        drawLine(c, "ПРОФИЛЬ", "V.E.C.T.O.R. / ACTIVE", x, y);
        drawLine(c, "ГОЛОСОВОЙ ВВОД", VectorConfig.voiceEnabled ? "ВКЛЮЧЁН" : "ВЫКЛЮЧЕН", x, y + 31);
        drawLine(c, "РАСПОЗНАВАНИЕ РЕЧИ", "VOSK / LOCAL", x, y + 62);
        drawLine(c, "ИИ", aiStatus(), x, y + 93);
        drawLine(c, "ПРОВАЙДЕР", VectorConfig.aiProvider.toUpperCase(), x, y + 124);
        c.fill(x, y + 166, panelX + panelWidth - 20, y + 216, 0xFF405466);
        c.drawText(textRenderer, Text.literal("Голос распознаётся локально. В облако отправляется"), x + 12, y + 177, 0xFFE1EDF4, false);
        c.drawText(textRenderer, Text.literal("только текст распознанной фразы — не аудиозапись."), x + 12, y + 192, 0xFFE1EDF4, false);
    }

    private void renderVoice(DrawContext c, int x, int y) {
        drawLine(c, "СОСТОЯНИЕ", VectorConfig.voiceEnabled ? "ВКЛЮЧЁН" : "ВЫКЛЮЧЕН", x, y);
        drawLine(c, "КЛАВИША", "V / УДЕРЖИВАТЬ", x, y + 31);
        drawLine(c, "ДВИЖОК", "VOSK / 16 KHZ / MONO", x, y + 62);
        drawLine(c, "ОБРАБОТКА", "ЛОКАЛЬНО НА ПК", x, y + 93);
        drawButton(c, x, y + 133, 300, 27, VectorConfig.voiceEnabled ? "ОТКЛЮЧИТЬ ГОЛОСОВОЙ ВВОД" : "ВКЛЮЧИТЬ ГОЛОСОВОЙ ВВОД");
    }

    private void renderAI(DrawContext c, int x, int y) {
        drawLine(c, "ПОДКЛЮЧЕНИЕ", aiStatus(), x, y);
        drawButton(c, x, y + 27, 330, 27,
                "ПРОВАЙДЕР: " + (VectorConfig.aiProvider.equals("gemini") ? "GEMINI" : "GROQ") + "  /  СМЕНИТЬ");
        c.drawText(textRenderer, Text.literal("МОДЕЛЬ"), x, y + 66, 0xFFE2EDF4, false);
        drawInput(c, x, y + 80, 330, 27, modelDraft, modelFocused, false);
        c.drawText(textRenderer, Text.literal("API-КЛЮЧ"), x, y + 119, 0xFFE2EDF4, false);
        String keyLabel = keyDraft.isEmpty()
                ? (VectorConfig.aiApiKey == null || VectorConfig.aiApiKey.isEmpty()
                    ? "Нажми и введи API-ключ" : "Ключ сохранён — введи новый для замены")
                : "•".repeat(Math.min(keyDraft.length(), 38));
        drawInput(c, x, y + 133, 330, 27, keyLabel, keyFocused, true);
        drawButton(c, x, y + 174, 158, 28, "СОХРАНИТЬ");
        drawButton(c, x + 170, y + 174, 160, 28, VectorConfig.aiEnabled ? "ОТКЛЮЧИТЬ ИИ" : "ВКЛЮЧИТЬ ИИ");
        c.drawText(textRenderer, Text.literal("Ключ хранится локально в config/vector/config.json."), x, y + 216, 0xFFD0DFE9, false);
        c.drawText(textRenderer, Text.literal("Groq: console.groq.com  •  Gemini: aistudio.google.com"), x, y + 231, 0xFFB5C9D8, false);
    }

    private void renderModules(DrawContext c, int x, int y) {
        moduleY = y;
        drawModule(c, "VOICE INPUT", "ГОТОВ", true);
        drawModule(c, "GROQ AI", VectorConfig.aiProvider.equals("groq") && VectorConfig.aiEnabled ? "ПОДКЛЮЧЁН" : "НЕ АКТИВЕН", VectorConfig.aiProvider.equals("groq") && VectorConfig.aiEnabled);
        drawModule(c, "GEMINI AI", VectorConfig.aiProvider.equals("gemini") && VectorConfig.aiEnabled ? "ПОДКЛЮЧЁН" : "НЕ АКТИВЕН", VectorConfig.aiProvider.equals("gemini") && VectorConfig.aiEnabled);
        drawModule(c, "INVENTORY ASSISTANT", "В РАЗРАБОТКЕ", false);
        drawModule(c, "RP / FACTION", "В РАЗРАБОТКЕ", false);
    }

    private void renderSettings(DrawContext c, int x, int y) {
        drawLine(c, "ИНДИКАТОР ЗАПИСИ", VectorConfig.showHud ? "ВКЛЮЧЁН" : "ВЫКЛЮЧЕН", x, y);
        drawLine(c, "УВЕДОМЛЕНИЯ", VectorConfig.notifications ? "ВКЛЮЧЕНЫ" : "ВЫКЛЮЧЕНЫ", x, y + 31);
        drawLine(c, "ЯЗЫК ИНТЕРФЕЙСА", VectorConfig.language.toUpperCase(), x, y + 62);\n        drawLine(c, "ОБРАЩЕНИЕ", addressLabel(), x, y + 93);
        drawButton(c, x, y + 103, 300, 27, "ПЕРЕКЛЮЧИТЬ ИНДИКАТОР");
        drawButton(c, x, y + 137, 300, 27, "ПЕРЕКЛЮЧИТЬ УВЕДОМЛЕНИЯ");
        drawButton(c, x, y + 171, 300, 27, "СМЕНИТЬ ЯЗЫК");\n        drawButton(c, x, y + 205, 300, 27, "СМЕНИТЬ ФОРМУ ОБРАЩЕНИЯ");
    }

    private void drawModule(DrawContext c, String name, String state, boolean ready) {
        c.fill(panelX + 143, moduleY, panelX + panelWidth - 18, moduleY + 29, 0xFF405466);
        c.drawText(textRenderer, Text.literal(name), panelX + 153, moduleY + 9, 0xFFFFFFFF, false);
        int w = textRenderer.getWidth(state);
        c.drawText(textRenderer, Text.literal(state), panelX + panelWidth - 28 - w, moduleY + 9,
                ready ? 0xFF8BF0BD : 0xFFE2C58A, false);
        moduleY += 36;
    }

    private void drawLine(DrawContext c, String label, String value, int x, int y) {
        c.drawText(textRenderer, Text.literal(label), x, y, 0xFFD0DFE9, false);
        int w = textRenderer.getWidth(value);
        c.drawText(textRenderer, Text.literal(value), panelX + panelWidth - 22 - w, y, 0xFF8BE0FF, false);
    }

    private void drawButton(DrawContext c, int x, int y, int w, int h, String label) {
        c.fill(x, y, x + w, y + h, 0xFF526D80);
        c.fill(x, y, x + 3, y + h, 0xFF62D7FF);
        c.drawText(textRenderer, Text.literal(label), x + 11, y + (h - 8) / 2, 0xFFFFFFFF, false);
    }

    private void drawInput(DrawContext c, int x, int y, int w, int h, String value, boolean focused, boolean masked) {
        c.fill(x, y, x + w, y + h, focused ? 0xFF60798C : 0xFF405466);
        c.fill(x, y, x + w, y + 1, focused ? 0xFF7BE0FF : 0xFF8198A8);
        c.drawText(textRenderer, Text.literal(value), x + 9, y + 9, 0xFFFFFFFF, false);
    }

    private String addressLabel() {\n        return "master".equals(VectorConfig.addressStyle) ? "ГОСПОДИН"\n                : "mistress".equals(VectorConfig.addressStyle) ? "ГОСПОЖА" : "НЕЙТРАЛЬНО";\n    }\n\n    private String aiStatus() {
        if (!VectorConfig.aiEnabled) return "ВЫКЛЮЧЕН";
        if (VectorConfig.aiApiKey == null || VectorConfig.aiApiKey.isBlank()) return "НУЖЕН API-КЛЮЧ";
        return "НАСТРОЕН";
    }

    private String tabTitle() {
        return switch (tab) {
            case OVERVIEW -> "СОСТОЯНИЕ СИСТЕМЫ";
            case VOICE -> "ГОЛОСОВОЙ МОДУЛЬ";
            case AI -> "ПОДКЛЮЧЕНИЕ НЕЙРОСЕТИ";
            case MODULES -> "МОДУЛИ АССИСТЕНТА";
            case SETTINGS -> "ПАРАМЕТРЫ ПРОФИЛЯ";
        };
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        for (int i = 0; i < Tab.values().length; i++) {
            int y = panelY + 66 + i * 39;
            if (inside(mouseX, mouseY, panelX + 8, y - 6, panelX + 120, y + 22)) {
                tab = Tab.values()[i];
                keyFocused = false;
                modelFocused = false;
                return true;
            }
        }

        int x = panelX + 145;
        int y = panelY + 64 + 30;
        if (tab == Tab.VOICE && inside(mouseX, mouseY, x, y + 133, x + 300, y + 160)) {
            VectorConfig.voiceEnabled = !VectorConfig.voiceEnabled;
            VectorConfig.save();
            return true;
        }
        if (tab == Tab.AI) {
            keyFocused = inside(mouseX, mouseY, x, y + 133, x + 330, y + 160);
            modelFocused = inside(mouseX, mouseY, x, y + 80, x + 330, y + 107);
            if (inside(mouseX, mouseY, x, y + 27, x + 330, y + 54)) {
                VectorConfig.aiProvider = VectorConfig.aiProvider.equals("groq") ? "gemini" : "groq";
                modelDraft = VectorConfig.aiProvider.equals("gemini") ? "gemini-2.5-flash" : "openai/gpt-oss-120b";
                VectorConfig.aiModel = modelDraft;
                VectorConfig.save();
                keyFocused = modelFocused = false;
                return true;
            }
            if (inside(mouseX, mouseY, x, y + 174, x + 158, y + 202)) {
                if (!keyDraft.isBlank()) VectorConfig.aiApiKey = keyDraft.trim();
                VectorConfig.aiModel = modelDraft.trim().isEmpty()
                        ? (VectorConfig.aiProvider.equals("gemini") ? "gemini-2.5-flash" : "openai/gpt-oss-120b")
                        : modelDraft.trim();
                if (VectorConfig.aiApiKey != null && !VectorConfig.aiApiKey.isBlank()) VectorConfig.aiEnabled = true;
                VectorConfig.save();
                keyDraft = "";
                keyFocused = modelFocused = false;
                return true;
            }
            if (inside(mouseX, mouseY, x + 170, y + 174, x + 330, y + 202)) {
                VectorConfig.aiEnabled = !VectorConfig.aiEnabled;
                VectorConfig.save();
                keyFocused = modelFocused = false;
                return true;
            }
            return true;
        }
        if (tab == Tab.SETTINGS) {
            if (inside(mouseX, mouseY, x, y + 103, x + 300, y + 130)) VectorConfig.showHud = !VectorConfig.showHud;
            else if (inside(mouseX, mouseY, x, y + 137, x + 300, y + 164)) VectorConfig.notifications = !VectorConfig.notifications;
            else if (inside(mouseX, mouseY, x, y + 171, x + 300, y + 198)) VectorConfig.language = VectorConfig.language.equals("ru") ? "en" : "ru";\n            else if (inside(mouseX, mouseY, x, y + 205, x + 300, y + 232)) {\n                VectorConfig.addressStyle = "neutral".equals(VectorConfig.addressStyle) ? "master"\n                        : "master".equals(VectorConfig.addressStyle) ? "mistress" : "neutral";\n            }
            else return super.mouseClicked(mouseX, mouseY, button);
            VectorConfig.save();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (tab == Tab.AI && (keyFocused || modelFocused) && !Character.isISOControl(chr)) {
            if (keyFocused && keyDraft.length() < 256) keyDraft += chr;
            if (modelFocused && modelDraft.length() < 100) modelDraft += chr;
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (tab == Tab.AI && (keyFocused || modelFocused)) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                keyFocused = modelFocused = false;
                return true;
            }
            if (Screen.hasControlDown() && keyCode == GLFW.GLFW_KEY_V && keyFocused) {
                if (client != null) {
                    String clipboard = client.keyboard.getClipboard();
                    if (clipboard != null && !clipboard.isEmpty()) {
                        String clean = clipboard.replaceAll("[\\r\\n\\t]", "").trim();
                        int remaining = 256 - keyDraft.length();
                        if (remaining > 0) keyDraft += clean.substring(0, Math.min(clean.length(), remaining));
                    }
                }
                return true;
            }
            if (Screen.hasControlDown() && keyCode == GLFW.GLFW_KEY_A) {
                if (keyFocused) keyDraft = "";
                if (modelFocused) modelDraft = "";
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (keyFocused && !keyDraft.isEmpty()) keyDraft = keyDraft.substring(0, keyDraft.length() - 1);
                if (modelFocused && !modelDraft.isEmpty()) modelDraft = modelDraft.substring(0, modelDraft.length() - 1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER) {
                keyFocused = modelFocused = false;
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private boolean inside(double mx, double my, int left, int top, int right, int bottom) {
        return mx >= left && mx <= right && my >= top && my <= bottom;
    }
}
