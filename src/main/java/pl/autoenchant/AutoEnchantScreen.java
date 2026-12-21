package pl.autoenchant;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * GUI pod klawiszem Z:
 *  - zakres % (min - max), np. 40-50
 *  - opoznienie miedzy kliknieciami (ms)
 *  - START / STOP
 *  - status maszyny
 */
public class AutoEnchantScreen extends Screen {
    private TextFieldWidget minField;
    private TextFieldWidget maxField;
    private TextFieldWidget delayField;
    private ButtonWidget startStopButton;

    public AutoEnchantScreen() {
        super(Text.literal("AutoEnchant - konfiguracja"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = 60;

        // --- Zakres min ---
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Min %:"), b -> {})
                .dimensions(cx - 160, y, 60, 20).build());
        minField = new TextFieldWidget(this.textRenderer, cx - 95, y, 70, 20, Text.literal("min"));
        minField.setText(String.valueOf(AutoEnchantConfig.minPercent));
        minField.setMaxLength(10);
        this.addDrawableChild(minField);

        // --- Zakres max ---
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Max %:"), b -> {})
                .dimensions(cx + 35, y, 60, 20).build());
        maxField = new TextFieldWidget(this.textRenderer, cx + 100, y, 70, 20, Text.literal("max"));
        maxField.setText(String.valueOf(AutoEnchantConfig.maxPercent));
        maxField.setMaxLength(10);
        this.addDrawableChild(maxField);

        y += 30;

        // --- Opoznienie ---
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Opoznienie (ms):"), b -> {})
                .dimensions(cx - 160, y, 110, 20).build());
        delayField = new TextFieldWidget(this.textRenderer, cx - 45, y, 80, 20, Text.literal("delay"));
        delayField.setText(String.valueOf(AutoEnchantConfig.delayMs));
        delayField.setMaxLength(6);
        this.addDrawableChild(delayField);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("(100 - 5000 ms)"), b -> {})
                .dimensions(cx + 45, y, 125, 20).build());

        y += 40;

        // --- START / STOP ---
        String label = EnchantAutomation.running ? "STOP" : "START";
        startStopButton = ButtonWidget.builder(Text.literal(label), b -> toggleRun())
                .dimensions(cx - 160, y, 150, 24).build();
        this.addDrawableChild(startStopButton);

        // --- Zamknij ---
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Zamknij (Z)"), b -> close())
                .dimensions(cx + 10, y, 160, 24).build());

        y += 40;

        // --- Presety ---
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Preset 40-50"), b -> {
            minField.setText("40");
            maxField.setText("50");
        }).dimensions(cx - 160, y, 100, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Preset 10-20"), b -> {
            minField.setText("10");
            maxField.setText("20");
        }).dimensions(cx - 50, y, 100, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Preset 0-100"), b -> {
            minField.setText("0");
            maxField.setText("100");
        }).dimensions(cx + 60, y, 110, 20).build());
    }

    private void toggleRun() {
        applyFields();
        if (EnchantAutomation.running) {
            EnchantAutomation.stop("Zatrzymano recznie.");
        } else {
            EnchantAutomation.start();
        }
        // odswiez etykiete przycisku
        startStopButton.setMessage(Text.literal(EnchantAutomation.running ? "STOP" : "START"));
    }

    private void applyFields() {
        try {
            String minS = minField.getText().trim().replace(',', '.');
            String maxS = maxField.getText().trim().replace(',', '.');
            String delayS = delayField.getText().trim();
            if (!minS.isEmpty()) AutoEnchantConfig.minPercent = Double.parseDouble(minS);
            if (!maxS.isEmpty()) AutoEnchantConfig.maxPercent = Double.parseDouble(maxS);
            if (!delayS.isEmpty()) AutoEnchantConfig.delayMs = Integer.parseInt(delayS);
        } catch (NumberFormatException e) {
            // zostaw stare wartosci
        }
        AutoEnchantConfig.save();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Najpierw widgety (pola tekstowe), zeby pisanie "z" w polu nie zamykalo GUI
        if (super.keyPressed(keyCode, scanCode, modifiers)) return true;
        if (keyCode == GLFW.GLFW_KEY_Z) {
            this.close();
            return true;
        }
        return false;
    }

    @Override
    public void close() {
        applyFields();
        super.close();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);

        int cx = this.width / 2;
        TextRenderer tr = this.textRenderer;

        context.drawCenteredTextWithShadow(tr, "§b§lAutoEnchant", cx, 20, 0xFFFFFF);
        context.drawCenteredTextWithShadow(tr, "§7Automatyczne klikanie przedmiotu \"Przebonuj przedmiot\"", cx, 34, 0xAAAAAA);

        int y = 110;
        String status = !EnchantAutomation.running
                ? "§c● MASZYNA STOP"
                : (EnchantAutomation.armed ? "§a● MASZYNA DZIALA" : "§e● CZEKA NA RECZNY ROLL");
        context.drawCenteredTextWithShadow(tr, status, cx, y, 0xFFFFFF);
        y += 14;
        context.drawCenteredTextWithShadow(tr, "§7Status: §f" + EnchantAutomation.lastStatus, cx, y, 0xFFFFFF);
        y += 14;
        if (!EnchantAutomation.targetBonus.isEmpty()) {
            context.drawCenteredTextWithShadow(tr, "§7Cel: §e" + EnchantAutomation.targetBonus, cx, y, 0xFFFFFF);
            y += 14;
        }
        if (!EnchantAutomation.lastRolled.isEmpty()) {
            context.drawCenteredTextWithShadow(tr, "§7Ostatni bonus: §e" + EnchantAutomation.lastRolled, cx, y, 0xFFFFFF);
            y += 14;
        }

        y += 10;
        context.drawCenteredTextWithShadow(tr, "§7Jak to dziala?", cx, y, 0xAAAAAA);
        y += 14;
        context.drawCenteredTextWithShadow(tr, "§81. Ustaw zakres % (np. 40-50) i kliknij START", cx, y, 0xAAAAAA);
        y += 12;
        context.drawCenteredTextWithShadow(tr, "§82. Wloz miecz i zalosuj 1 raz recznie", cx, y, 0xAAAAAA);
        y += 12;
        context.drawCenteredTextWithShadow(tr, "§83. Potem maszyna klika sama - stop gdy bonus w zakresie", cx, y, 0xAAAAAA);
        y += 12;
        context.drawCenteredTextWithShadow(tr, "§84. Stop takze przy braku zaczarowan", cx, y, 0xAAAAAA);
        y += 12;
        context.drawCenteredTextWithShadow(tr, "§7Wartosc ujemna (np. -45%) tez pasuje do zakresu 40-50", cx, y, 0xAAAAAA);
        y += 12;
        context.drawCenteredTextWithShadow(tr, "§7STOP w kazdej chwili: nacisnij §eZ §7przy otwartym GUI z przedmiotem", cx, y, 0xAAAAAA);
        y += 12;
        context.drawCenteredTextWithShadow(tr, "§7Sprawdzany bonus: §etylko Dodatkowe obrazenia §7(reszta lore ignorowana)", cx, y, 0xAAAAAA);
        y += 12;
        context.drawCenteredTextWithShadow(tr, "§7Zakres sprawdzany po pierwszym kliknieciu (nowy roll)", cx, y, 0xAAAAAA);

        // Aktualny zakres pod polem
        y = this.height - 30;
        String range = String.format(Locale.US, "§7Aktualny zakres: §e%.1f - %.1f%%  §7|  Opoznienie: §e%d ms",
                AutoEnchantConfig.minPercent, AutoEnchantConfig.maxPercent, AutoEnchantConfig.delayMs);
        context.drawCenteredTextWithShadow(tr, range, cx, y, 0xFFFFFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
