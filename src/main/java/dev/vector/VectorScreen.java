package dev.vector;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class VectorScreen extends Screen {
    private enum Tab { OVERVIEW, VOICE, AI, MODULES, SETTINGS, SOUNDS }
    private Tab tab = Tab.OVERVIEW;
    private int panelX, panelY, panelWidth, panelHeight;
    private String keyDraft = "";
    private String modelDraft = "";
    private boolean keyFocused, modelFocused;
    private long openedAt = System.currentTimeMillis();
    private long tabChangedAt = openedAt;
    private int moduleY;
    private final float[] tabHover = new float[6];
    private String bindingAction;
    private String sliderTarget;
    private String colorTarget = "background";
    private float pickerHue, pickerSaturation = 0.65f, pickerBrightness = 0.75f;
    private double pointerX, pointerY, lastClickX, lastClickY;
    private long lastClickAt;

    public VectorScreen() {
        super(Text.literal("V.E.C.T.O.R."));
        modelDraft = VectorConfig.aiModel == null ? "" : VectorConfig.aiModel;
    }

    @Override public boolean shouldPause() { return false; }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        pointerX = mouseX;
        pointerY = mouseY;
        panelWidth = Math.min(760, width - 24);
        panelHeight = Math.min(440, height - 24);
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;

        float open = ease(Math.min(1f, (System.currentTimeMillis() - openedAt) / 260f));
        c.getMatrices().push();
        c.getMatrices().translate(width / 2.0, height / 2.0, 0);
        c.getMatrices().scale(0.96f + 0.04f * open, 0.96f + 0.04f * open, 1f);
        c.getMatrices().translate(-width / 2.0, -height / 2.0, 0);

        int bgAlpha = Math.round(MathHelper.clamp(VectorConfig.backgroundOpacity, 15, 95) * 2.55f);
        int bg = (bgAlpha << 24) | (VectorConfig.backgroundColor & 0xFFFFFF);
        int accent = 0xFF000000 | (VectorConfig.accentColor & 0xFFFFFF);
        int outline = 0xFF000000 | (VectorConfig.outlineColor & 0xFFFFFF);

        drawRounded(c, panelX, panelY, panelWidth, panelHeight, 18, outline);
        drawRounded(c, panelX + 2, panelY + 2, panelWidth - 4, panelHeight - 4, 16, bg);
        drawRounded(c, panelX + 20, panelY + 5, 58, 3, 2, accent);

        c.drawText(textRenderer, Text.literal("V.E.C.T.O.R."), panelX + 20, panelY + 15, 0xFFFFFFFF, true);
        c.drawText(textRenderer, Text.literal("PERSONAL AI INTERFACE  /  MINECRAFT CLIENT"), panelX + 20, panelY + 29, 0xFFB7CFDF, false);
        drawIsland(c, mouseX, mouseY, accent);

        int sidebarWidth = 154;
        c.fill(panelX + 10, panelY + 51, panelX + sidebarWidth, panelY + panelHeight - 12, 0x55203040);
        c.fill(panelX + sidebarWidth, panelY + 51, panelX + sidebarWidth + 1, panelY + panelHeight - 12, outline);
        String[] labels = {"ОБЗОР", "ГОЛОС", "ИИ", "МОДУЛИ", "ЦВЕТА", "ЗВУКИ"};
        for (int i = 0; i < Tab.values().length; i++) {
            int ty = panelY + 69 + i * 43;
            boolean selected = tab == Tab.values()[i];
            boolean hover = inside(mouseX, mouseY, panelX + 17, ty - 7, panelX + sidebarWidth - 8, ty + 22);
            tabHover[i] = MathHelper.clamp(tabHover[i] + (hover ? 0.18f : -0.18f), 0f, 1f);
            float scale = 1.0f + 0.025f * ease(tabHover[i]);
            float centerX = panelX + 80f, centerY = ty + 7f;
            c.getMatrices().push();
            c.getMatrices().translate(centerX, centerY, 0);
            c.getMatrices().scale(scale, scale, 1f);
            c.getMatrices().translate(-centerX, -centerY, 0);
            int fill = selected ? 0xCC31566D : hover ? 0x88436F87 : 0x44304050;
            drawRounded(c, panelX + 17, ty - 7, sidebarWidth - 25, 29, 10, fill);
            if (selected) drawRounded(c, panelX + 24, ty + 4, 3, 8, 2, accent);
            c.drawText(textRenderer, Text.literal(labels[i]), panelX + 28, ty + 3,
                    selected || hover ? 0xFFFFFFFF : 0xFFC5D6E2, false);
            c.getMatrices().pop();
        }

        int x = panelX + sidebarWidth + 22;
        int y = panelY + 66;
        c.drawText(textRenderer, Text.literal(tabTitle()), x, y, 0xFFFFFFFF, true);
        c.fill(x, y + 15, panelX + panelWidth - 20, y + 16, outline);

        float tabFade = ease(Math.min(1f, (System.currentTimeMillis() - tabChangedAt) / 180f));
        c.getMatrices().push();
        c.getMatrices().translate(0, (1f - tabFade) * 5f, 0);
        switch (tab) {
            case OVERVIEW -> renderOverview(c, x, y + 29, accent);
            case VOICE -> renderVoice(c, x, y + 29, accent);
            case AI -> renderAI(c, x, y + 29, accent);
            case MODULES -> renderModules(c, x, y + 29, accent);
            case SETTINGS -> renderSettings(c, x, y + 29, accent);
            case SOUNDS -> renderSounds(c, x, y + 29, accent);
        }
        c.getMatrices().pop();
        c.drawText(textRenderer, Text.literal("J  /  ЗАКРЫТЬ"), panelX + panelWidth - 100, panelY + panelHeight - 24, 0xFF91A9B8, false);
        c.getMatrices().pop();
        super.render(c, mouseX, mouseY, delta);
    }

    private void drawIsland(DrawContext c, int mx, int my, int accent) {
        int w = 188, h = 27;
        int x = panelX + (panelWidth - w) / 2, y = panelY + 8;
        boolean hover = inside(mx, my, x, y, x + w, y + h);
        drawRounded(c, x, y, w, h, 14, 0xFF070C12);
        c.drawText(textRenderer, Text.literal("●  VECTOR  /  " + (VectorConfig.aiEnabled ? "ONLINE" : "STANDBY")),
                x + 12, y + 9, hover ? 0xFFFFFFFF : 0xFFBBD3E2, false);
        long t = System.currentTimeMillis();
        for (int i = 0; i < 4; i++) {
            int bar = 3 + (int)(Math.abs(Math.sin(t / 180.0 + i * 1.1)) * 8);
            c.fill(x + w - 37 + i * 6, y + 20 - bar, x + w - 34 + i * 6, y + 20, accent);
        }
    }

    private void renderOverview(DrawContext c, int x, int y, int accent) {
        int orbX = x + 90, orbY = y + 132;
        drawOrb(c, orbX, orbY, accent);
        c.drawText(textRenderer, Text.literal("V.E.C.T.O.R."), x + 220, y + 40, 0xFFFFFFFF, true);
        c.drawText(textRenderer, Text.literal("ИИ-ПОМОЩНИК"), x + 220, y + 56, accent, false);
        c.drawText(textRenderer, Text.literal("Система готова к работе"), x + 220, y + 82, 0xFFD4E2EB, false);
        drawLine(c, "ГОЛОС", VectorConfig.voiceEnabled ? "АКТИВЕН" : "ОТКЛЮЧЁН", x + 220, y + 112);
        drawLine(c, "РАСПОЗНАВАНИЕ", "VOSK / LOCAL", x + 220, y + 134);
        drawLine(c, "НЕЙРОСЕТЬ", aiStatus(), x + 220, y + 156);
        c.fill(x, y + 244, panelX + panelWidth - 22, y + 286, 0x553A5669);
        c.drawText(textRenderer, Text.literal("МИКРОФОН АКТИВЕН ПРИ УДЕРЖАНИИ " + keyName(VectorConfig.pushToTalkKey) + "."), x + 12, y + 254, 0xFFE0EDF4, false);
        c.drawText(textRenderer, Text.literal("В облако отправляется распознанный текст, не аудио."), x + 12, y + 269, 0xFFB8CCD9, false);
    }

    private void drawOrb(DrawContext c, int cx, int cy, int accent) {
        long time = System.currentTimeMillis();
        int r = 54;
        c.fill(cx-r-18, cy-1, cx+r+18, cy+1, 0x223BBDD9);
        c.fill(cx-1, cy-r-18, cx+1, cy+r+18, 0x223BBDD9);
        int ar=(accent>>16)&255, ag=(accent>>8)&255, ab=accent&255;
        for (int yy=-r; yy<=r; yy++) {
            double ny=(double)yy/r;
            double edge=Math.sqrt(Math.max(0.0,1.0-ny*ny));
            int half=(int)(edge*r);
            for (int xx=-half; xx<=half; xx++) {
                double nx=(double)xx/r;
                double light=Math.max(0.0,1.0-Math.sqrt((nx+0.34)*(nx+0.34)+(ny+0.38)*(ny+0.38))*0.92);
                double shade=0.36+0.38*edge+0.30*light;
                int shimmer=(int)(Math.sin(time/420.0+yy*0.09+xx*0.045)*7);
                int rr=Math.max(0,Math.min(255,(int)(ar*shade)+shimmer));
                int gg=Math.max(0,Math.min(255,(int)(ag*shade)+shimmer));
                int bb=Math.max(0,Math.min(255,(int)(ab*shade)+shimmer));
                int alpha=(int)(225+30*edge);
                c.fill(cx+xx,cy+yy,cx+xx+1,cy+yy+1,(alpha<<24)|(rr<<16)|(gg<<8)|bb);
            }
            if (yy%5==0) {
                int lineHalf=(int)(edge*r);
                c.fill(cx-lineHalf,cy+yy,cx+lineHalf,cy+yy+1,0x337DEBFF);
            }
        }
        // Curved meridian highlights give the sphere depth without a heavyweight 3D renderer.
        for (int yy=-r+5; yy<r-4; yy+=2) {
            double edge=Math.sqrt(Math.max(0.0,1.0-(double)(yy*yy)/(r*r)));
            int arc=(int)(Math.cos((double)yy/r*1.35)*r*0.52);
            int extent=(int)(edge*2);
            c.fill(cx+arc,cy+yy,cx+arc+2,cy+yy+2,0x997DEBFF);
            c.fill(cx-arc-1,cy+yy,cx-arc+1,cy+yy+2,0x557DEBFF);
        }
        c.fill(cx-22,cy-30,cx+1,cy-27,0xAAE9FCFF);
        c.fill(cx-30,cy-24,cx-24,cy-19,0x667DEBFF);
        int orbit=(int)(time/22L%360L);
        for(int ring=0;ring<3;ring++) {
            double phase=Math.toRadians(orbit+ring*120);
            int px=cx+(int)(Math.cos(phase)*(r+11));
            int py=cy+(int)(Math.sin(phase)*(r*0.42+8));
            c.fill(px-3,py-3,px+4,py+4,0x5539CFFF);
            c.fill(px-1,py-1,px+2,py+2,0xFFFFFFFF);
        }
        c.fill(cx-3,cy-3,cx+4,cy+4,0xFFFFFFFF);
    }

    private void renderVoice(DrawContext c, int x, int y, int accent) {
        drawLine(c, "СОСТОЯНИЕ", VectorConfig.voiceEnabled ? "ВКЛЮЧЁН" : "ВЫКЛЮЧЕН", x, y);
        drawLine(c, "КЛАВИША ЗАПИСИ", keyName(VectorConfig.pushToTalkKey) + " / УДЕРЖИВАТЬ", x, y + 25);
        drawLine(c, "КЛАВИША МЕНЮ", keyName(VectorConfig.menuKey), x, y + 50);
        drawLine(c, "РАСПОЗНАВАНИЕ", "VOSK / 16 KHZ / MONO", x, y + 75);
        drawLine(c, "ОБРАБОТКА", "ЛОКАЛЬНО НА ПК", x, y + 100);
        drawButton(c, x, y + 130, 300, 26, VectorConfig.voiceEnabled ? "ОТКЛЮЧИТЬ МИКРОФОН" : "ВКЛЮЧИТЬ МИКРОФОН", accent);
        drawButton(c, x, y + 165, 145, 26, bindingAction != null && bindingAction.equals("ptt") ? "НАЖМИ КЛАВИШУ..." : "БИНД ЗАПИСИ", accent);
        drawButton(c, x + 155, y + 165, 145, 26, bindingAction != null && bindingAction.equals("menu") ? "НАЖМИ КЛАВИШУ..." : "БИНД МЕНЮ", accent);
        drawLine(c, "ОЗВУЧКА ОТВЕТОВ", VectorConfig.ttsEnabled ? "ВКЛЮЧЕНА" : "ВЫКЛЮЧЕНА", x, y + 205);
        drawLine(c, "СИСТЕМНЫЙ ГОЛОС", currentVoiceLabel(), x, y + 225);
        drawButton(c, x, y + 246, 145, 26, VectorConfig.ttsEnabled ? "TTS: ВКЛЮЧЁН" : "TTS: ВЫКЛЮЧЕН", accent);
        drawButton(c, x + 155, y + 246, 145, 26, "СМЕНИТЬ ГОЛОС", accent);
        drawButton(c, x, y + 281, 300, 26, "ПРОВЕРИТЬ ЗВУЧАНИЕ", accent);
        drawSlider(c, x, y + 317, 300, "ГРОМКОСТЬ TTS", VectorConfig.ttsVolume);
        c.drawText(textRenderer, Text.literal(VoiceOutput.getLastError().isBlank()
                ? "Озвучка Windows работает локально, без облака."
                : VoiceOutput.getLastError()), x, y + 341, 0xFFBFD0DC, false);
    }

    private String currentVoiceLabel() {
        String selected = VectorConfig.ttsVoice;
        if (selected == null || selected.isBlank()) selected = "По умолчанию Windows";
        if (selected.length() > 35) selected = selected.substring(0, 32) + "...";
        return selected;
    }

    private void renderAI(DrawContext c, int x, int y, int accent) {
        drawLine(c, "ПОДКЛЮЧЕНИЕ", aiStatus(), x, y);
        drawButton(c, x, y + 27, 330, 27, "ПРОВАЙДЕР: " + VectorConfig.aiProvider.toUpperCase() + "  /  СМЕНИТЬ", accent);
        c.drawText(textRenderer, Text.literal("МОДЕЛЬ"), x, y + 66, 0xFFE2EDF4, false);
        drawInput(c, x, y + 80, 330, 27, modelDraft, modelFocused);
        c.drawText(textRenderer, Text.literal("API-КЛЮЧ"), x, y + 119, 0xFFE2EDF4, false);
        String savedKey = "gemini".equals(VectorConfig.aiProvider) ? VectorConfig.geminiApiKey : VectorConfig.groqApiKey;
        String keyLabel = keyDraft.isEmpty() ? (savedKey == null || savedKey.isEmpty()
                ? "Нажми и введи API-ключ" : "Ключ сохранён — введи новый для замены") : "•".repeat(Math.min(keyDraft.length(), 38));
        drawInput(c, x, y + 133, 330, 27, keyLabel, keyFocused);
        drawButton(c, x, y + 174, 158, 28, "СОХРАНИТЬ", accent);
        drawButton(c, x + 170, y + 174, 160, 28, VectorConfig.aiEnabled ? "ОТКЛЮЧИТЬ ИИ" : "ВКЛЮЧИТЬ ИИ", accent);
        c.drawText(textRenderer, Text.literal("Ключ хранится локально в config/vector/config.json."), x, y + 216, 0xFFD0DFE9, false);
        c.drawText(textRenderer, Text.literal("Groq: console.groq.com  •  Gemini: aistudio.google.com"), x, y + 231, 0xFFB5C9D8, false);
    }

    private void renderModules(DrawContext c, int x, int y, int accent) {
        moduleY = y;
        drawModule(c, "VOICE INPUT", "ГОТОВ", true, accent);
        drawModule(c, "GROQ AI", VectorConfig.aiProvider.equals("groq") && VectorConfig.aiEnabled ? "ВКЛЮЧЁН" : "НЕ АКТИВЕН", VectorConfig.aiProvider.equals("groq") && VectorConfig.aiEnabled, accent);
        drawModule(c, "GEMINI AI", VectorConfig.aiProvider.equals("gemini") && VectorConfig.aiEnabled ? "ВКЛЮЧЁН" : "НЕ АКТИВЕН", VectorConfig.aiProvider.equals("gemini") && VectorConfig.aiEnabled, accent);
        drawModule(c, "INVENTORY ASSISTANT", "ДОСТУПЕН", true, accent);
        drawModule(c, "MOD ADAPTERS", "ТРЕБУЮТ ИНТЕГРАЦИИ", false, accent);
    }

    private void renderSettings(DrawContext c, int x, int y, int accent) {
        drawLine(c, "ЦВЕТ ПАНЕЛИ", colorTarget.toUpperCase(java.util.Locale.ROOT), x, y);
        drawButton(c, x, y + 22, 94, 26, "ФОН", accent);
        drawButton(c, x + 101, y + 22, 94, 26, "АКЦЕНТ", accent);
        drawButton(c, x + 202, y + 22, 98, 26, "КОНТУР", accent);
        drawColorField(c, x, y + 59, 240, 144);
        drawHueBar(c, x, y + 214, 240, 12);
        int selected = currentPickerColor();
        drawRounded(c, x + 253, y + 65, 47, 47, 12, 0xFF000000 | selected);
        String hex = String.format(java.util.Locale.ROOT, "#%06X", selected & 0xFFFFFF);
        c.drawText(textRenderer, Text.literal(hex), x + 251, y + 120, 0xFFFFFFFF, false);
        drawSlider(c, x, y + 246, 300, "ПРОЗРАЧНОСТЬ ПАНЕЛИ",
                (95 - VectorConfig.backgroundOpacity) / 80.0f);
        c.drawText(textRenderer, Text.literal("ПЕРЕТАСКИВАЙ МАРКЕР ПО ПАЛИТРЕ И ПОЛОСЕ ОТТЕНКА"),
                x, y + 282, 0xFFBFD0DC, false);
        c.drawText(textRenderer, Text.literal("Изменения применяются сразу"), x, y + 300, 0xFF91A9B8, false);
    }

    private void drawColorField(DrawContext c, int x, int y, int w, int h) {
        int cols = 30, rows = 18;
        int cellW = w / cols, cellH = h / rows;
        for (int row = 0; row < rows; row++) {
            float brightness = 1f - row / (float)(rows - 1);
            for (int col = 0; col < cols; col++) {
                float saturation = col / (float)(cols - 1);
                int color = java.awt.Color.HSBtoRGB(pickerHue, saturation, brightness);
                c.fill(x + col * cellW, y + row * cellH,
                        x + (col + 1) * cellW, y + (row + 1) * cellH, 0xFF000000 | color);
            }
        }
        int cx = x + Math.round(pickerSaturation * (w - 1));
        int cy = y + Math.round((1f - pickerBrightness) * (h - 1));
        drawPickerRing(c, cx, cy);
    }

    private void drawHueBar(DrawContext c, int x, int y, int w, int h) {
        int segments = 60;
        for (int i = 0; i < segments; i++) {
            int color = java.awt.Color.HSBtoRGB(i / (float)segments, 1f, 1f);
            int left = x + i * w / segments;
            int right = x + (i + 1) * w / segments;
            c.fill(left, y, right, y + h, 0xFF000000 | color);
        }
        int marker = x + Math.round(pickerHue * (w - 1));
        drawRounded(c, marker - 2, y - 3, 4, h + 6, 2, 0xFFFFFFFF);
    }

    private void drawPickerRing(DrawContext c, int cx, int cy) {
        for (int yy = -5; yy <= 5; yy++) {
            int span = (int)Math.sqrt(Math.max(0, 25 - yy * yy));
            c.fill(cx - span - 1, cy + yy, cx - span + 1, cy + yy + 1, 0xFF101820);
            c.fill(cx + span, cy + yy, cx + span + 2, cy + yy + 1, 0xFFFFFFFF);
        }
    }

    private int currentPickerColor() {
        return switch (colorTarget) {
            case "accent" -> VectorConfig.accentColor;
            case "outline" -> VectorConfig.outlineColor;
            default -> VectorConfig.backgroundColor;
        };
    }

    private void loadPickerColor() {
        int color = currentPickerColor();
        float[] hsb = java.awt.Color.RGBtoHSB((color >> 16) & 255,
                (color >> 8) & 255, color & 255, null);
        pickerHue = hsb[0];
        pickerSaturation = hsb[1];
        pickerBrightness = hsb[2];
    }

    private void updatePicker(double mouseX, double mouseY, boolean hueBar) {
        int x = panelX + 186;
        int y = panelY + 95;
        if (hueBar) {
            pickerHue = Math.max(0f, Math.min(1f, (float)(mouseX - x) / 240f));
        } else {
            pickerSaturation = Math.max(0f, Math.min(1f, (float)(mouseX - x) / 240f));
            pickerBrightness = 1f - Math.max(0f, Math.min(1f, (float)(mouseY - (y + 59)) / 144f));
        }
        int rgb = java.awt.Color.HSBtoRGB(pickerHue, pickerSaturation, pickerBrightness) & 0xFFFFFF;
        if ("accent".equals(colorTarget)) VectorConfig.accentColor = rgb;
        else if ("outline".equals(colorTarget)) VectorConfig.outlineColor = rgb;
        else VectorConfig.backgroundColor = rgb;
        VectorConfig.save();
    }

    private void renderSounds(DrawContext c, int x, int y, int accent) {
        drawLine(c, "ЗВУКИ ИНТЕРФЕЙСА", VectorConfig.uiSounds ? "ВКЛЮЧЕНЫ" : "ВЫКЛЮЧЕНЫ", x, y);
        drawLine(c, "ГОЛОСОВЫЕ СИГНАЛЫ", VectorConfig.voiceSounds ? "ВКЛЮЧЕНЫ" : "ВЫКЛЮЧЕНЫ", x, y + 28);
        drawButton(c, x, y + 45, 145, 27, "UI-ЗВУКИ: ВКЛ/ВЫКЛ", accent);
        drawButton(c, x + 155, y + 45, 145, 27, "СИГНАЛЫ: ВКЛ/ВЫКЛ", accent);
        drawButton(c, x, y + 84, 145, 27, "ЗВУК КЛИКА: " + VectorConfig.clickSound.toUpperCase(), accent);
        drawButton(c, x + 155, y + 84, 145, 27, "ЗВУК СТАРТА: " + VectorConfig.voiceStartSound.toUpperCase(), accent);
        drawButton(c, x, y + 123, 145, 27, "ЗВУК ОТВЕТА: " + VectorConfig.responseSound.toUpperCase(), accent);
        drawButton(c, x + 155, y + 123, 145, 27, "ТЕСТ ОТВЕТА", accent);
        drawButton(c, x, y + 162, 145, 27, "ТЕСТ СТАРТА", accent);
        drawButton(c, x + 155, y + 162, 145, 27, "ТЕСТ КЛИКА", accent);
    }

    private void drawModule(DrawContext c, String name, String state, boolean ready, int accent) {
        c.fill(panelX + 185, moduleY, panelX + panelWidth - 20, moduleY + 30, 0x553D5668);
        c.fill(panelX + 185, moduleY, panelX + 187, moduleY + 30, accent);
        c.drawText(textRenderer, Text.literal(name), panelX + 197, moduleY + 10, 0xFFFFFFFF, false);
        int w = textRenderer.getWidth(state);
        c.drawText(textRenderer, Text.literal(state), panelX + panelWidth - 30 - w, moduleY + 10,
                ready ? 0xFF8BF0BD : 0xFFE2C58A, false);
        moduleY += 38;
    }

    private void drawLine(DrawContext c, String label, String value, int x, int y) {
        c.drawText(textRenderer, Text.literal(label), x, y, 0xFFD0DFE9, false);
        int w = textRenderer.getWidth(value);
        c.drawText(textRenderer, Text.literal(value), panelX + panelWidth - 28 - w, y, 0xFF8BE0FF, false);
    }

    private void drawRounded(DrawContext c, int x, int y, int w, int h, int radius, int color) {
        int r = Math.min(radius, Math.min(w, h) / 2);
        for (int row = 0; row < h; row++) {
            int inset = 0;
            if (row < r) inset = r - 1 - (int)Math.floor(Math.sqrt(r*r - (r-row-0.5)*(r-row-0.5)));
            else if (row >= h-r) { int d = row-(h-r); inset = r - 1 - (int)Math.floor(Math.sqrt(r*r - (d+0.5)*(d+0.5))); }
            c.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    private void drawButton(DrawContext c, int x, int y, int w, int h, String label, int accent) {
        boolean hover = inside(pointerX, pointerY, x, y, x + w, y + h);
        float scale = hover ? 1.018f : 1.0f;
        c.getMatrices().push();
        c.getMatrices().translate(x + w / 2.0, y + h / 2.0, 0);
        c.getMatrices().scale(scale, scale, 1f);
        c.getMatrices().translate(-(x + w / 2.0), -(y + h / 2.0), 0);
        drawRounded(c, x, y, w, h, 11, hover ? 0xEE526F83 : 0xCC304454);
        drawRounded(c, x + 1, y + 1, w - 2, h - 2, 10, hover ? 0xCC3C596D : 0xAA263B4C);
        if (hover) drawRounded(c, x + 10, y + 2, w - 20, 1, 1, 0x887DEBFF);
        if (System.currentTimeMillis() - lastClickAt < 150 && inside(lastClickX, lastClickY, x, y, x + w, y + h)) {
            c.fill(x, y, x + w, y + h, 0x55FFFFFF);
        }
        c.drawText(textRenderer, Text.literal(label), x + 9, y + (h - 8) / 2, 0xFFFFFFFF, false);
        c.getMatrices().pop();
    }

    private void drawSlider(DrawContext c, int x, int y, int width, String label, float value) {
        float clamped = Math.max(0f, Math.min(1f, value));
        c.drawText(textRenderer, Text.literal(label), x, y, 0xFFD0DFE9, false);
        String percent = Math.round(clamped * 100f) + "%";
        c.drawText(textRenderer, Text.literal(percent), x + width - textRenderer.getWidth(percent), y, 0xFF8BE0FF, false);
        int trackY = y + 14;
        drawRounded(c, x, trackY, width, 6, 3, 0xFF263B4A);
        drawRounded(c, x, trackY, Math.max(6, Math.round(width * clamped)), 6, 3, 0xFF55D8FF);
        int knobX = x + Math.round((width - 8) * clamped);
        drawRounded(c, knobX, trackY - 3, 8, 12, 4, 0xFFFFFFFF);
    }

    private void setSliderValue(double mouseX) {
        int x = panelX + 186;
        float value = (float)Math.max(0.0, Math.min(1.0, (mouseX - x) / 300.0));
        if ("volume".equals(sliderTarget)) VectorConfig.soundVolume = value;
        else if ("opacity".equals(sliderTarget)) VectorConfig.backgroundOpacity = 35 + Math.round(value * 65f);
        else if ("tts".equals(sliderTarget)) VectorConfig.ttsVolume = value;
    }

    private void drawPalette(DrawContext c, int x, int y, int[] colors, int selected) {
        for (int i = 0; i < colors.length; i++) {
            int sx = x + i * 11;
            c.fill(sx, y, sx + 9, y + 9, 0xFF000000 | colors[i]);
            if (colors[i] == selected) {
                c.fill(sx - 1, y - 1, sx + 10, y, 0xFFFFFFFF);
                c.fill(sx - 1, y + 9, sx + 10, y + 10, 0xFFFFFFFF);
            }
        }
    }

    private void drawInput(DrawContext c, int x, int y, int w, int h, String value, boolean focused) {
        drawRounded(c, x, y, w, h, 9, focused ? 0xEE526D80 : 0xCC304454);
        drawRounded(c, x + 8, y + 2, w - 16, 1, 1, focused ? 0x887BE0FF : 0x558198A8);
        c.drawText(textRenderer, Text.literal(value), x + 9, y + 9, 0xFFFFFFFF, false);
    }

    
    private String aiStatus() {
        if (!VectorConfig.aiEnabled) return "ВЫКЛЮЧЕН";
        if (VectorConfig.groqApiKey.isBlank() && VectorConfig.geminiApiKey.isBlank()) return "НУЖЕН API-КЛЮЧ";
        return "НАСТРОЕН";
    }
    private String tabTitle() {
        return switch (tab) {
            case OVERVIEW -> "ЦЕНТР УПРАВЛЕНИЯ";
            case VOICE -> "ГОЛОСОВОЙ МОДУЛЬ";
            case AI -> "ПОДКЛЮЧЕНИЕ НЕЙРОСЕТИ";
            case MODULES -> "АРХИТЕКТУРА МОДУЛЕЙ";
            case SETTINGS -> "ПЕРСОНАЛИЗАЦИЯ";
            case SOUNDS -> "ЗВУКОВОЙ МОДУЛЬ";
        };
    }
    private static float ease(float v) { return v * v * (3f - 2f * v); }

    private void playUiSound() {
        if (!VectorConfig.uiSounds || client == null) return;
        Identifier event = switch (VectorConfig.clickSound) {
            case "soft" -> Identifier.of("minecraft", "block.note_block.hat");
            case "click" -> Identifier.of("minecraft", "ui.button.click");
            default -> Identifier.of("minecraft", "block.amethyst_block.chime");
        };
        float pitch = "digital".equals(VectorConfig.clickSound) ? 1.35f : 1.0f;
        client.getSoundManager().play(new PositionedSoundInstance(event, SoundCategory.MASTER,
                VectorConfig.soundVolume, pitch, Random.create(), false, 0,
                net.minecraft.client.sound.SoundInstance.AttenuationType.NONE, 0, 0, 0, true));
    }

    private void playPreviewStartSound() {
        if (client == null) return;
        Identifier event = switch (VectorConfig.voiceStartSound) {
            case "ping" -> Identifier.of("minecraft", "entity.experience_orb.pickup");
            case "soft" -> Identifier.of("minecraft", "block.note_block.hat");
            default -> Identifier.of("minecraft", "block.amethyst_block.chime");
        };
        client.getSoundManager().play(new PositionedSoundInstance(event, SoundCategory.MASTER,
                VectorConfig.soundVolume, 1.35f, Random.create(), false, 0,
                net.minecraft.client.sound.SoundInstance.AttenuationType.NONE, 0, 0, 0, true));
    }

    private void playPreviewSound() {
        if (client == null) return;
        Identifier event = switch (VectorConfig.responseSound) {
            case "ping" -> Identifier.of("minecraft", "entity.experience_orb.pickup");
            case "soft" -> Identifier.of("minecraft", "block.note_block.hat");
            default -> Identifier.of("minecraft", "block.amethyst_block.chime");
        };
        client.getSoundManager().play(new PositionedSoundInstance(event, SoundCategory.MASTER,
                VectorConfig.soundVolume, 1.0f, Random.create(), false, 0,
                net.minecraft.client.sound.SoundInstance.AttenuationType.NONE, 0, 0, 0, true));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        lastClickX = mx; lastClickY = my; lastClickAt = System.currentTimeMillis();
        for (int i = 0; i < Tab.values().length; i++) {
            int ty = panelY + 69 + i * 43;
            if (inside(mx, my, panelX + 17, ty - 7, panelX + 146, ty + 22)) {
                if (tab != Tab.values()[i]) { tab = Tab.values()[i]; tabChangedAt = System.currentTimeMillis(); playUiSound(); }
                keyFocused = modelFocused = false;
                return true;
            }
        }
        int x = panelX + 186, y = panelY + 66 + 29;
        if (tab == Tab.VOICE && inside(mx, my, x, y + 133, x + 300, y + 161)) {
            VectorConfig.voiceEnabled = !VectorConfig.voiceEnabled; VectorConfig.save(); playUiSound(); return true;
        }
        if (tab == Tab.VOICE) {
            if (inside(mx, my, x, y + 165, x + 145, y + 191)) { bindingAction = "ptt"; return true; }
            if (inside(mx, my, x + 155, y + 165, x + 300, y + 191)) { bindingAction = "menu"; return true; }
            if (inside(mx, my, x, y + 246, x + 145, y + 272)) {
                VectorConfig.ttsEnabled = !VectorConfig.ttsEnabled;
                if (!VectorConfig.ttsEnabled) VoiceOutput.stop();
                VectorConfig.save(); playUiSound(); return true;
            }
            if (inside(mx, my, x + 155, y + 246, x + 300, y + 272)) {
                java.util.List<String> voices = VoiceOutput.getVoices();
                if (voices.isEmpty()) VoiceOutput.refreshVoices();
                else {
                    int current = voices.indexOf(VectorConfig.ttsVoice);
                    VectorConfig.ttsVoice = current < 0 ? voices.get(0)
                            : current >= voices.size() - 1 ? "" : voices.get(current + 1);
                    VectorConfig.save();
                }
                playUiSound(); return true;
            }
            if (inside(mx, my, x, y + 281, x + 300, y + 307)) {
                VoiceOutput.speak("Проверка голосового модуля V.E.C.T.O.R. Голосовая связь работает.");
                return true;
            }
            if (inside(mx, my, x, y + 317, x + 300, y + 340)) {
                sliderTarget = "tts"; setSliderValue(mx); VectorConfig.save(); return true;
            }
        }
        if (tab == Tab.AI) {
            keyFocused = inside(mx, my, x, y + 133, x + 330, y + 160);
            modelFocused = inside(mx, my, x, y + 80, x + 330, y + 107);
            if (inside(mx, my, x, y + 27, x + 330, y + 54)) {
                VectorConfig.aiProvider = VectorConfig.aiProvider.equals("gemini") ? "groq" : "gemini";
                modelDraft = VectorConfig.aiProvider.equals("gemini") ? VectorConfig.geminiModel : VectorConfig.groqModel;
                keyDraft = ""; VectorConfig.save(); playUiSound(); return true;
            }
            if (inside(mx, my, x, y + 174, x + 158, y + 202)) {
                String model = modelDraft.trim().isEmpty() ? (VectorConfig.aiProvider.equals("gemini") ? "gemini-2.5-flash" : "openai/gpt-oss-120b") : modelDraft.trim();
                if (VectorConfig.aiProvider.equals("gemini")) { VectorConfig.geminiModel = model; if (!keyDraft.isBlank()) VectorConfig.geminiApiKey = keyDraft.trim(); }
                else { VectorConfig.groqModel = model; if (!keyDraft.isBlank()) VectorConfig.groqApiKey = keyDraft.trim(); }
                VectorConfig.aiModel = model;
                if (!VectorConfig.groqApiKey.isBlank() || !VectorConfig.geminiApiKey.isBlank()) VectorConfig.aiEnabled = true;
                VectorConfig.save(); keyDraft = ""; keyFocused = modelFocused = false; playUiSound(); return true;
            }
            if (inside(mx, my, x + 170, y + 174, x + 330, y + 202)) {
                VectorConfig.aiEnabled = !VectorConfig.aiEnabled; VectorConfig.save(); playUiSound(); return true;
            }
            return true;
        }
        if (tab == Tab.SETTINGS) {
            int[] backgrounds = {0x101820,0x182535,0x202B32,0x2A2034,0x172C2B,0x26364A,0x35252A,0x293044,0x183A45,0x243B35,0x3A3025,0x202020};
            int[] accents = {0x55D8FF,0xA78BFA,0x70E1B2,0xFFB86B,0xFF7EA8,0xFFFFFF,0x7AA2F7,0xF7768E,0x9ECE6A,0xE0AF68,0xBB9AF7,0x2AC3DE};
            if (inside(mx,my,x,y+142,x+132,y+152)) {
                int index = Math.max(0, Math.min(backgrounds.length-1, (int)((mx-x)/11)));
                VectorConfig.backgroundColor = backgrounds[index];
            } else if (inside(mx,my,x,y+177,x+132,y+187)) {
                int index = Math.max(0, Math.min(accents.length-1, (int)((mx-x)/11)));
                VectorConfig.accentColor = accents[index];
            } else if (inside(mx,my,x,y+212,x+132,y+222)) {
                int index = Math.max(0, Math.min(accents.length-1, (int)((mx-x)/11)));
                VectorConfig.outlineColor = accents[index];
            } else if (inside(mx,my,x,y+239,x+300,y+261)) {
                sliderTarget = "volume"; setSliderValue(mx); VectorConfig.save(); return true;
            } else if (inside(mx,my,x,y+275,x+300,y+297)) {
                sliderTarget = "opacity"; setSliderValue(mx); VectorConfig.save(); return true;
            } else if (inside(mx,my,x,y+62,x+145,y+86)) VectorConfig.showHud = !VectorConfig.showHud;
            else if (inside(mx,my,x+155,y+62,x+300,y+86)) VectorConfig.notifications = !VectorConfig.notifications;
            else if (inside(mx,my,x,y+91,x+145,y+115)) VectorConfig.voiceGender = "female".equals(VectorConfig.voiceGender) ? "male" : "female";
            else if (inside(mx,my,x+155,y+91,x+300,y+115)) VectorConfig.uiSounds = !VectorConfig.uiSounds;
            else return super.mouseClicked(mx,my,button);
            VectorConfig.save(); playUiSound(); return true;
        }
        if (tab == Tab.SOUNDS) {
            if (inside(mx,my,x,y+45,x+145,y+72)) VectorConfig.uiSounds=!VectorConfig.uiSounds;
            else if (inside(mx,my,x+155,y+45,x+300,y+72)) VectorConfig.voiceSounds=!VectorConfig.voiceSounds;
            else if (inside(mx,my,x,y+84,x+145,y+111)) VectorConfig.clickSound=nextSound(VectorConfig.clickSound);
            else if (inside(mx,my,x+155,y+84,x+300,y+111)) VectorConfig.voiceStartSound=nextResponseSound(VectorConfig.voiceStartSound);
            else if (inside(mx,my,x,y+123,x+145,y+150)) VectorConfig.responseSound=nextResponseSound(VectorConfig.responseSound);
            else if (inside(mx,my,x+155,y+123,x+300,y+150)) { playPreviewSound(); return true; }
            else if (inside(mx,my,x,y+162,x+145,y+189)) { playPreviewStartSound(); return true; }
            else if (inside(mx,my,x+155,y+162,x+300,y+189)) { playUiSound(); return true; }
            else return super.mouseClicked(mx,my,button);
            VectorConfig.save(); playUiSound(); return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private int nextColor(int current) {
        int[] colors = {0x182535,0x151A2C,0x202B32,0x2A2034,0x172C2B};
        return cycle(colors,current);
    }
    private int nextAccent(int current) {
        int[] colors = {0x55D8FF,0xA78BFA,0x70E1B2,0xFFB86B,0xFF7EA8};
        return cycle(colors,current);
    }
    private int cycle(int[] colors,int current) {
        for(int i=0;i<colors.length;i++) if(colors[i]==current) return colors[(i+1)%colors.length];
        return colors[0];
    }
    private String nextSound(String current) { return switch(current) { case "digital" -> "soft"; case "soft" -> "click"; default -> "digital"; }; }
    private String nextResponseSound(String current) { return switch(current) { case "chime" -> "ping"; case "ping" -> "soft"; default -> "chime"; }; }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == 0 && (tab == Tab.SETTINGS || tab == Tab.VOICE) && sliderTarget != null) {
            setSliderValue(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && sliderTarget != null) {
            sliderTarget = null;
            VectorConfig.save();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override public boolean charTyped(char chr, int modifiers) {
        if (tab == Tab.AI && (keyFocused || modelFocused) && !Character.isISOControl(chr)) {
            if (keyFocused && keyDraft.length() < 256) keyDraft += chr;
            if (modelFocused && modelDraft.length() < 100) modelDraft += chr;
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (bindingAction != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { bindingAction = null; return true; }
            if (bindingAction.equals("ptt")) VectorClient.rebindPushToTalk(keyCode);
            else VectorClient.rebindMenu(keyCode);
            bindingAction = null; playUiSound(); return true;
        }
        if (tab == Tab.AI && (keyFocused || modelFocused)) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { keyFocused = modelFocused = false; return true; }
            if (Screen.hasControlDown() && keyCode == GLFW.GLFW_KEY_V && keyFocused && client != null) {
                String clip = client.keyboard.getClipboard();
                if (clip != null) { String clean = clip.replaceAll("[\\r\\n\\t]", "").trim(); int left = 256 - keyDraft.length(); if (left > 0) keyDraft += clean.substring(0, Math.min(clean.length(), left)); }
                return true;
            }
            if (Screen.hasControlDown() && keyCode == GLFW.GLFW_KEY_A) { if (keyFocused) keyDraft = ""; if (modelFocused) modelDraft = ""; return true; }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) { if (keyFocused && !keyDraft.isEmpty()) keyDraft = keyDraft.substring(0,keyDraft.length()-1); if (modelFocused && !modelDraft.isEmpty()) modelDraft = modelDraft.substring(0,modelDraft.length()-1); return true; }
            if (keyCode == GLFW.GLFW_KEY_ENTER) { keyFocused = modelFocused = false; return true; }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private String keyName(int code) {
        String name = GLFW.glfwGetKeyName(code, 0);
        return name == null ? "KEY " + code : name.toUpperCase(java.util.Locale.ROOT);
    }

    private boolean inside(double mx,double my,int l,int t,int r,int b) { return mx>=l && mx<=r && my>=t && my<=b; }
}
