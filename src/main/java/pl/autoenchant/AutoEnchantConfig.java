package pl.autoenchant;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Prosta konfiguracja zapisywana do config/autoenchant.json
 */
public class AutoEnchantConfig {
    public static double minPercent = 40.0;
    public static double maxPercent = 50.0;
    public static int delayMs = 500;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("autoenchant.json");
    }

    public static void load() {
        Path path = configPath();
        if (!Files.exists(path)) {
            save();
            return;
        }
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            if (obj.has("minPercent")) minPercent = obj.get("minPercent").getAsDouble();
            if (obj.has("maxPercent")) maxPercent = obj.get("maxPercent").getAsDouble();
            if (obj.has("delayMs")) delayMs = obj.get("delayMs").getAsInt();
        } catch (Exception e) {
            // ignoruj - zostana domyslne wartosci
        }
        clamp();
    }

    public static void save() {
        clamp();
        JsonObject obj = new JsonObject();
        obj.addProperty("minPercent", minPercent);
        obj.addProperty("maxPercent", maxPercent);
        obj.addProperty("delayMs", delayMs);
        try {
            Path path = configPath();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(obj), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // ignoruj
        }
    }

    private static void clamp() {
        if (delayMs < 100) delayMs = 100;
        if (delayMs > 5000) delayMs = 5000;
        // min/max moze byc ujemne - nie ograniczamy mocno, tylko sensownie
        if (minPercent < -1000) minPercent = -1000;
        if (minPercent > 1000) minPercent = 1000;
        if (maxPercent < -1000) maxPercent = -1000;
        if (maxPercent > 1000) maxPercent = 1000;
    }
}
