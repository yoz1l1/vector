package dev.vector;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public final class VectorScreen extends Screen {
    private enum Tab { OVERVIEW, VOICE, MODULES, SETTINGS }
    private Tab tab = Tab.OVERVIEW;

    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;

    public VectorScreen() {
        super(Text.literal("V.E.C.T.O.R."));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        panelWidth = Math.min(520, width - 24);
        panelHeight = Math.min(320, height - 24);
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;

        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF20A101B);
        context.fill(panelX, panelY, panelX + panelWidth, panelY + 2, 0xFF22B8FF);
        context.fill(panelX, panelY + 2, panelX + 104, panelY + panelHeight, 0xE6101B2B);
        context.fill(panelX + 104, panelY + 2, panelX + 105, panelY + panelHeight, 0xFF173B55);

        context.drawText(textRenderer, Text.literal("V.E.C.T.O.R."), panelX + 14, panelY + 15, 0xFF55CFFF, false);
        context.drawText(textRenderer, Text.literal("VOICE ASSISTANT  /  PROFILE"), panelX + 14, panelY + 29, 0xFF8297AC, false);

        drawTab(context, "ОБЗОР", Tab.OVERVIEW, 0);
        drawTab(context, "ГОЛОС", Tab.VOICE, 1);
        drawTab(context, "МОДУЛИ", Tab.MODULES, 2);
        drawTab(context, "НАСТРОЙКИ", Tab.SETTINGS, 3);

        int contentX = panelX + 122;
        int contentY = panelY + 58;
        context.drawText(textRenderer, Text.literal(tabTitle()), contentX, contentY, 0xFFFFFFFF, false);
        context.fill(contentX, contentY + 14, panelX + panelWidth - 16, contentY + 15, 0xFF24445D);

        switch (tab) {
            case OVERVIEW -> renderOverview(context, contentX, contentY + 28);
            case VOICE -> renderVoice(context, contentX, contentY + 28);
            case MODULES -> renderModules(context, contentX, contentY + 28);
            case SETTINGS -> renderSettings(context, contentX, contentY + 28);
        }

        context.drawText(textRenderer, Text.literal("J — МЕНЮ     V — PUSH TO TALK     ESC — ЗАКРЫТЬ"),
                panelX + 14, panelY + panelHeight - 16, 0xFF71869B, false);
        super.render(context, mouseX, mouseY, delta);
    }

    private void drawTab(DrawContext context, String label, Tab target, int index) {
        int y = panelY + 62 + index * 34;
        boolean selected = tab == target;
        if (selected) {
            context.fill(panelX + 8, y - 5, panelX + 96, y + 20, 0xFF153B55);
            context.fill(panelX + 8, y - 5, panelX + 10, y + 20, 0xFF39C5FF);
        }
        context.drawText(textRenderer, Text.literal(label), panelX + 18, y + 3,
                selected ? 0xFF67D5FF : 0xFF9BAFC2, false);
    }

    private void renderOverview(DrawContext context, int x, int y) {
        drawLine(context, "ПРОФИЛЬ", "V.E.C.T.O.R. / ACTIVE", x, y);
        drawLine(context, "ГОЛОСОВОЙ ВВОД", VectorConfig.voiceEnabled ? "ВКЛЮЧЁН" : "ВЫКЛЮЧЕН", x, y + 27);
        drawLine(context, "РАСПОЗНАВАНИЕ", "VOSK / LOCAL", x, y + 54);
        drawLine(context, "ЯЗЫК", VectorConfig.language.equals("ru") ? "РУССКИЙ" : "ENGLISH", x, y + 81);
        drawLine(context, "ИИ-ПОДКЛЮЧЕНИЕ", "НЕ НАСТРОЕНО", x, y + 108);
        context.drawText(textRenderer, Text.literal("Аудио обрабатывается локально на устройстве."),
                x, y + 148, 0xFF8DA5B8, false);
    }

    private void renderVoice(DrawContext context, int x, int y) {
        drawLine(context, "ГОЛОСОВОЙ ВВОД", VectorConfig.voiceEnabled ? "ВКЛЮЧЁН" : "ВЫКЛЮЧЕН", x, y);
        drawLine(context, "КЛАВИША", "V / УДЕРЖИВАТЬ", x, y + 27);
        drawLine(context, "ДВИЖОК", "VOSK / 16 KHZ / MONO", x, y + 54);
        drawLine(context, "ЯЗЫК МОДЕЛИ", "РУССКИЙ", x, y + 81);
        drawButton(context, x, y + 119, "ПЕРЕКЛЮЧИТЬ ГОЛОСОВОЙ ВВОД");
    }

    private void renderModules(DrawContext context, int x, int y) {
        moduleY = y;
        drawModule(context, "VOICE INPUT", "ГОТОВ", "LOCAL");
        drawModule(context, "GROQ AI", "НЕ ПОДКЛЮЧЁН", "PLANNED");
        drawModule(context, "GEMINI FALLBACK", "НЕ ПОДКЛЮЧЁН", "PLANNED");
        drawModule(context, "INVENTORY ASSISTANT", "В РАЗРАБОТКЕ", "PLANNED");
        drawModule(context, "RP / FACTION", "В РАЗРАБОТКЕ", "PLANNED");
    }

    private void renderSettings(DrawContext context, int x, int y) {
        drawLine(context, "ИНДИКАТОР ЗАПИСИ", VectorConfig.showHud ? "ВКЛЮЧЁН" : "ВЫКЛЮЧЕН", x, y);
        drawLine(context, "УВЕДОМЛЕНИЯ", VectorConfig.notifications ? "ВКЛЮЧЕНЫ" : "ВЫКЛЮЧЕНЫ", x, y + 27);
        drawLine(context, "ЯЗЫК ИНТЕРФЕЙСА", VectorConfig.language.toUpperCase(), x, y + 54);
        drawButton(context, x, y + 91, "ПЕРЕКЛЮЧИТЬ ИНДИКАТОР");
        drawButton(context, x, y + 121, "ПЕРЕКЛЮЧИТЬ УВЕДОМЛЕНИЯ");
        drawButton(context, x, y + 151, "СМЕНИТЬ ЯЗЫК");
    }

    private void drawModule(DrawContext context, String name, String state, String tag) {
        int y = moduleY;
        context.fill(panelX + 120, y, panelX + panelWidth - 14, y + 27, 0xFF101D2B);
        context.drawText(textRenderer, Text.literal(name), panelX + 130, y + 5, 0xFFD8E9F5, false);
        int stateWidth = textRenderer.getWidth(state);
        context.drawText(textRenderer, Text.literal(state),
                panelX + panelWidth - 25 - stateWidth, y + 5,
                tag.equals("LOCAL") ? 0xFF61D8A5 : 0xFF91A4B7, false);
        moduleY += 34;
    }

    private int moduleY;

    private void drawLine(DrawContext context, String label, String value, int x, int y) {
        context.drawText(textRenderer, Text.literal(label), x, y, 0xFF8298AC, false);
        int valueWidth = textRenderer.getWidth(value);
        context.drawText(textRenderer, Text.literal(value),
                panelX + panelWidth - 20 - valueWidth, y, 0xFF64D1FF, false);
    }

    private void drawButton(DrawContext context, int x, int y, String label) {
        context.fill(x, y, panelX + panelWidth - 18, y + 23, 0xFF15344B);
        context.fill(x, y, x + 2, y + 23, 0xFF32BFFF);
        context.drawText(textRenderer, Text.literal(label), x + 10, y + 7, 0xFFE0F5FF, false);
    }

    private String tabTitle() {
        return switch (tab) {
            case OVERVIEW -> "СИСТЕМА";
            case VOICE -> "ГОЛОСОВОЙ МОДУЛЬ";
            case MODULES -> "МОДУЛИ АССИСТЕНТА";
            case SETTINGS -> "ПАРАМЕТРЫ ПРОФИЛЯ";
        };
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        for (int i = 0; i < 4; i++) {
            int y = panelY + 62 + i * 34;
            if (mouseX >= panelX + 8 && mouseX <= panelX + 100 && mouseY >= y - 5 && mouseY <= y + 20) {
                tab = Tab.values()[i];
                return true;
            }
        }

        int x = panelX + 122;
        int y = panelY + 58 + 28;
        if (tab == Tab.VOICE && inside(mouseX, mouseY, x, y + 119, panelX + panelWidth - 18, y + 142)) {
            VectorConfig.voiceEnabled = !VectorConfig.voiceEnabled;
            VectorConfig.save();
            return true;
        }
        if (tab == Tab.SETTINGS) {
            if (inside(mouseX, mouseY, x, y + 91, panelX + panelWidth - 18, y + 114)) {
                VectorConfig.showHud = !VectorConfig.showHud;
            } else if (inside(mouseX, mouseY, x, y + 121, panelX + panelWidth - 18, y + 144)) {
                VectorConfig.notifications = !VectorConfig.notifications;
            } else if (inside(mouseX, mouseY, x, y + 151, panelX + panelWidth - 18, y + 174)) {
                VectorConfig.language = VectorConfig.language.equals("ru") ? "en" : "ru";
            } else {
                return super.mouseClicked(mouseX, mouseY, button);
            }
            VectorConfig.save();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean inside(double mouseX, double mouseY, int left, int top, int right, int bottom) {
        return mouseX >= left && mouseX <= right && mouseY >= top && mouseY <= bottom;
    }
}
