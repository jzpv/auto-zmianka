package pl.autoenchant;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Glowna logika maszyny:
 *  - szuka w otwartym GUI przedmiotu z lore "Zaczaruj przedmiot"
 *  - sprawdza linie "Nie posiadasz zaczarowania przedmiotu!" -> STOP + komunikat na czacie
 *  - parsuje ostatni wylosowany bonus (np. "Dodatkowe obrazenia -4%")
 *  - jesli wartosc w zakresie [min, max] (lub wartosc bezwzgledna) -> STOP + komunikat
 *  - w przeciwnym razie klika przedmiot co `delayMs`
 */
public class EnchantAutomation {
    public static boolean running = false;
    public static long lastClickMs = 0;
    public static String lastStatus = "Nie uruchomiono";
    public static String lastRolled = "";
    public static String targetBonus = "";
    public static int clicksDone = 0;

    /** Maszyna zaczyna klikac dopiero po tym, jak gracz sam raz zalosuje. */
    public static boolean armed = false;
    /** Wartosc "Dodatkowe obrazenia" zaobserwowana na starcie - czekamy, az sie zmieni. */
    private static Double baselineValue = null;

    /** Jedyny bonus, ktory jest brany pod uwage przy sprawdzaniu zakresu. */
    public static final String TARGET_BONUS_NAME = "Dodatkowe obrazenia";

    private static final Pattern PERCENT_PATTERN = Pattern.compile("([-+]?\\d+[.,]?\\d*)\\s*%");
    private static final Pattern BACKTICK_PATTERN = Pattern.compile("`([^`]+)`");
    private static final Pattern QUOTE_PATTERN = Pattern.compile("'([^']+)'");

    public static void start() {
        running = true;
        lastClickMs = 0;
        lastStatus = "Uruchomiono - otworz GUI z przedmiotem";
        lastRolled = "";
        targetBonus = "";
        clicksDone = 0;
        armed = false;
        baselineValue = null;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            sendChat(client, "§a[AutoEnchant] §fUruchomiono. Zakres: §e"
                    + AutoEnchantConfig.minPercent + "-" + AutoEnchantConfig.maxPercent
                    + "%§f, opoznienie: §e" + AutoEnchantConfig.delayMs + " ms§f.");
            sendChat(client, "§e[AutoEnchant] §fWloz miecz do GUI i §ezalosuj 1 raz recznie§f - potem maszyna przejmie klikanie.");
        }
    }

    public static void stop(String reason) {
        running = false;
        lastStatus = reason;
    }

    public static void tick(MinecraftClient client) {
        if (!running) return;
        if (client.player == null || client.interactionManager == null) return;
        if (client.currentScreen == null) return; // GUI zamkniete - pauza
        if (client.currentScreen instanceof AutoEnchantScreen) return; // nie klikaj w GUI konfiguracji

        long now = System.currentTimeMillis();
        if (now - lastClickMs < AutoEnchantConfig.delayMs) return;

        ClientPlayerEntity player = client.player;
        ScreenHandler handler = player.currentScreenHandler;
        if (handler == null) return;

        // 1) Znajdz przedmiot do klikniecia
        Slot targetSlot = null;
        List<String> loreLines = null;

        for (Slot slot : handler.slots) {
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            List<String> lines = getLoreLines(stack);
            if (lines.isEmpty()) continue;
            String joined = normalize(String.join("\n", lines));
            if (isEnchantTarget(joined)) {
                targetSlot = slot;
                loreLines = lines;
                break;
            }
        }

        if (targetSlot == null) {
            lastStatus = "Nie znaleziono przedmiotu w GUI - czekam...";
            lastClickMs = now;
            return;
        }

        String joinedLower = normalize(String.join("\n", loreLines));

        // 2) Brak zaczarowan -> STOP + komunikat na czacie
        if (joinedLower.contains("nie posiadasz")) {
            running = false;
            lastStatus = "Skonczyly sie zaczarowania!";
            sendChat(client, "§c[AutoEnchant] §fSkonczyly sie zaczarowania! Brak zaczarowanych przedmiotow. Maszyna zatrzymana.");
            return;
        }

        // 3) Patrzymy WYLACZNIE na bonus "Dodatkowe obrazenia" - reszta lore jest ignorowana
        targetBonus = TARGET_BONUS_NAME;

        Map<String, Double> rolled = parseRolledBonuses(loreLines);
        Double value = findValueForBonus(rolled, TARGET_BONUS_NAME);

        // --- UZBROJENIE: dopoki gracz sam nie zalosuje, maszyna NIE klika ---
        // Dzieki temu nie klika, zanim wlozysz miecz do GUI.
        if (!armed) {
            if (value == null) {
                baselineValue = null;
                lastStatus = "Wloz miecz do GUI i zalosuj 1 raz recznie.";
            } else if (baselineValue == null) {
                baselineValue = value;
                lastStatus = "Zalosuj 1 raz recznie - maszyna czeka.";
            } else if (!baselineValue.equals(value)) {
                armed = true;
                baselineValue = null;
                lastStatus = "Wykryto reczny roll - maszyna przejmuje.";
                sendChat(client, "§a[AutoEnchant] §fWykryto reczny roll - maszyna przejmuje sterowanie.");
            } else {
                lastStatus = "Zalosuj 1 raz recznie - maszyna czeka.";
            }
            if (!armed) {
                lastClickMs = now;  // nie klikamy, tylko czekamy
                return;
            }
        }

        if (value == null) {
            lastStatus = "Brak danych o bonusie \"Dodatkowe obrazenia\" - pauza.";
            lastClickMs = now;
            return;
        }

        {
            lastRolled = formatPercent(value);

            // Po recznym rollu maszyna przejmuje, wiec zakres oceniamy od razu.
            boolean canEvaluate = true;

            double low = Math.min(AutoEnchantConfig.minPercent, AutoEnchantConfig.maxPercent);
            double high = Math.max(AutoEnchantConfig.minPercent, AutoEnchantConfig.maxPercent);

            // Pasuje jesli sama wartosc w zakresie LUB wartosc bezwzgledna w zakresie
            // (np. -45% pasuje do 40-50, a -45% pasuje tez do -50..-40)
            boolean inRange = (value >= low && value <= high)
                    || (Math.abs(value) >= low && Math.abs(value) <= high);

            if (inRange && canEvaluate) {
                running = false;
                lastStatus = "Wylosowano " + lastRolled + " w zakresie!";
                String namePart = (targetBonus != null && !targetBonus.isEmpty()) ? " §e" + targetBonus : "";
                sendChat(client, "§a[AutoEnchant] §fWylosowano" + namePart + " §e" + lastRolled
                        + " §fw zakresie §e" + AutoEnchantConfig.minPercent + "-" + AutoEnchantConfig.maxPercent
                        + "%§f! Zatrzymano.");
                return;
            }
        }

        // 4) Kliknij przedmiot
        try {
            client.interactionManager.clickSlot(handler.syncId, targetSlot.id, 0, SlotActionType.PICKUP, player);
            clicksDone++;
            lastClickMs = now;
            lastStatus = "Klikniecie #" + clicksDone + ", oczekiwanie na nowy bonus...";
        } catch (Exception e) {
            lastStatus = "Blad klikniecia: " + e.getMessage();
            lastClickMs = now;
        }
    }

    // ---------- Pomocnicze ----------

    /**
     * Rozpoznaje przedmiot do przebonowania po tresci tooltipa (juz znormalizowanej:
     * male litery, bez polskich znakow). Obsluguje zarowno "Przebonuj przedmiot",
     * jak i starsze warianty "Zaczaruj przedmiot".
     */
    static boolean isEnchantTarget(String normalizedJoined) {
        boolean rerollHint = normalizedJoined.contains("przemienisz bonus")
                || normalizedJoined.contains("przemieniasz bonus")
                || normalizedJoined.contains("przebonuj")
                || normalizedJoined.contains("zaczaruj przedmiot");
        boolean rolledSection = normalizedJoined.contains("ostatnie wylosowane");
        boolean ourBonus = normalizedJoined.contains("dodatkowe obrazen");
        return (rerollHint && (rolledSection || ourBonus))
                || (rolledSection && ourBonus)
                || (rerollHint && normalizedJoined.contains("kliknij"));
    }


    private static List<String> getLoreLines(ItemStack stack) {
        List<String> lines = new ArrayList<>();
        try {
            // Tooltip zawiera nazwe + lore. Text#getString() zwraca juz czysty tekst
            // bez kodow formatowania (kolory, pogrubienia, kursywa), wiec porownania
            // dzialaja niezaleznie od kolorow uzytych przez serwer.
            List<Text> tooltip = stack.getTooltip(Item.TooltipContext.DEFAULT, MinecraftClient.getInstance().player, TooltipType.BASIC);
            for (Text t : tooltip) {
                lines.add(sanitize(t.getString()));
            }
        } catch (Exception e) {
            // fallback: puste
        }
        return lines;
    }

    /**
     * Dodatkowe zabezpieczenie na "kolorowe" formatowanie serwerow:
     *  - usuwa pozostawione kody formatowania (np. literalne "§a"),
     *  - zamienia twarde/nietypowe spacje (NBSP, waskie spacje) na zwykla spacje,
     *  - usuwa znaki zerowej szerokosci,
     *  - ujednolica minus i znak procentu (minus typograficzny, pelna szerokosc).
     */
    static String sanitize(String s) {
        if (s == null) return "";
        String out = s.replaceAll("§.", "");
        out = out.replaceAll("[\\u00A0\\u2000-\\u200A\\u202F\\u205F\\u3000]", " ");
        out = out.replace("\u200B", "").replace("\u200C", "").replace("\u200D", "")
                 .replace("\uFEFF", "");
        out = out.replace('\u2212', '-')   // MINUS SIGN
                 .replace('\u2013', '-')   // EN DASH
                 .replace('\u2014', '-')   // EM DASH
                 .replace('\uFF05', '%');  // pelna szerokosc %
        return out;
    }

    /**
     * Z linii typu:
     * "UWAGA! Klikajac ten przedmiot przemieniasz bonus `DODATKOWE OBRAZENIA` bezpowrotnie!"
     * wyciaga: DODATKOWE OBRAZENIA
     */
    static String extractTargetBonus(List<String> lines) {
        for (String line : lines) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("przemieniasz bonus") || lower.contains("uwaga")) {
                Matcher m = BACKTICK_PATTERN.matcher(line);
                if (m.find()) return m.group(1).trim();
                Matcher q = QUOTE_PATTERN.matcher(line);
                if (q.find()) return q.group(1).trim();
            }
        }
        return null;
    }

    /**
     * Parsuje sekcje po "Ostatnie wylosowane bonusy:" do linii "UWAGA"/"Koszt":
     * "• Dodatkowe obrazenia -4%" -> {"dodatkowe obrazenia": -4.0}
     */
    static Map<String, Double> parseRolledBonuses(List<String> lines) {
        Map<String, Double> result = new LinkedHashMap<>();
        boolean inSection = false;
        for (String raw : lines) {
            String line = raw.trim();
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("ostatnie wylosowane")) {
                inSection = true;
                continue;
            }
            if (inSection) {
                if (lower.contains("uwaga") || lower.contains("koszt") || lower.contains("nie posiadasz")
                        || lower.contains("kliknij") || lower.contains("przebonow")) {
                    break;
                }
                Matcher m = PERCENT_PATTERN.matcher(line);
                if (m.find()) {
                    String numStr = m.group(1).replace(',', '.');
                    try {
                        double val = Double.parseDouble(numStr);
                        String name = line.substring(0, m.start()).trim();
                        // usun znaczniki listy: • · - » >
                        name = name.replaceAll("^[•·\\-»>\\s]+", "").trim();
                        if (!name.isEmpty()) {
                            result.put(name.toLowerCase(Locale.ROOT), val);
                        } else {
                            result.put("bonus_" + result.size(), val);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return result;
    }

    static Double findValueForBonus(Map<String, Double> rolled, String bonusName) {
        if (rolled.isEmpty() || bonusName == null) return null;
        String target = normalize(bonusName);
        // 1) dokladne dopasowanie
        for (Map.Entry<String, Double> e : rolled.entrySet()) {
            if (normalize(e.getKey()).equals(target)) return e.getValue();
        }
        // 2) czesciowe (np. cel "DODATKOWE OBRAZENIA" vs "dodatkowe obrazenia")
        for (Map.Entry<String, Double> e : rolled.entrySet()) {
            String k = normalize(e.getKey());
            if (k.contains(target) || target.contains(k)) return e.getValue();
        }
        return null;
    }

    /**
     * Normalizacja nazwy bonusu: male litery, pojedyncze spacje, bez polskich znakow
     * (zeby "Dodatkowe obrażenia" = "dodatkowe obrazenia").
     */
    private static String normalize(String s) {
        String out = s.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        return out.replace('ą', 'a')
                .replace('ć', 'c')
                .replace('ę', 'e')
                .replace('ł', 'l')
                .replace('ń', 'n')
                .replace('ó', 'o')
                .replace('ś', 's')
                .replace('ź', 'z')
                .replace('ż', 'z');
    }

    private static String formatPercent(double v) {
        if (v == Math.floor(v)) return String.format(Locale.US, "%d%%", (long) v);
        return String.format(Locale.US, "%.1f%%", v);
    }

    public static void notifyChat(MinecraftClient client, String msg) {
        sendChat(client, msg);
    }

    private static void sendChat(MinecraftClient client, String msg) {
        if (client.player != null) {
            client.player.sendMessage(Text.literal(msg), false);
        }
    }
}
