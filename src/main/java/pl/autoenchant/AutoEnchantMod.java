package pl.autoenchant;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * AutoEnchant - automatyczne klikanie przedmiotu "Przebonuj przedmiot"
 * do wylosowania bonusu "Dodatkowe obrazenia" w wybranym zakresie %.
 *
 * Uzycie:
 *  - Z (w swiecie) = otwarcie GUI konfiguracji
 *  - Z (w GUI konfiguracji) = zamkniecie GUI (obslugiwane w AutoEnchantScreen)
 *  - Z (przy otwartym GUI z przedmiotem) = natychmiastowy STOP maszyny
 */
public class AutoEnchantMod implements ClientModInitializer {
    public static final String MOD_ID = "autoenchant";

    private boolean zWasDown = false;
    private long lastActionMs = 0;

    /** Minimalny odstep miedzy reakcjami na Z - chroni przed "mignieciem" GUI. */
    private static final long DEBOUNCE_MS = 400;

    @Override
    public void onInitializeClient() {
        AutoEnchantConfig.load();

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(MinecraftClient client) {
        handleZKey(client);
        EnchantAutomation.tick(client);
    }

    /**
     * Klawisz Z czytany z surowego stanu klawiatury (a nie przez KeyBinding),
     * dzieki czemu dziala rowniez przy otwartym GUI kontenera.
     */
    private void handleZKey(MinecraftClient client) {
        long window = client.getWindow().getHandle();
        boolean down = InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_Z);
        boolean pressed = down && !zWasDown;
        zWasDown = down;
        if (!pressed) return;

        Screen current = client.currentScreen;

        // Nasze GUI obsluguje Z samo (w keyPressed). Tutaj go nie ruszamy,
        // inaczej to samo nacisniecie zamyka GUI od razu po otwarciu.
        if (current instanceof AutoEnchantScreen) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastActionMs < DEBOUNCE_MS) return;

        // Swiat / brak GUI -> otworz konfiguracje
        if (current == null) {
            lastActionMs = now;
            client.setScreen(new AutoEnchantScreen());
            return;
        }

        // GUI kontenera (np. GUI z przedmiotem) -> Z = STOP
        if (current instanceof HandledScreen) {
            lastActionMs = now;
            if (EnchantAutomation.running) {
                EnchantAutomation.stop("Zatrzymano klawiszem Z.");
                EnchantAutomation.notifyChat(client, "§c[AutoEnchant] §fMaszyna zatrzymana klawiszem Z.");
            } else {
                EnchantAutomation.notifyChat(client, "§7[AutoEnchant] Maszyna jest zatrzymana. Zamknij to GUI i nacisnij Z, aby otworzyc konfiguracje.");
            }
        }
        // Inne ekrany (czat, ekwipunek gracza itp.) ignorujemy, zeby nie przeszkadzac w pisaniu
    }
}
