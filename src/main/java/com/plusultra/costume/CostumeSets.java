package com.plusultra.costume;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.entity.EquipmentSlot;
import org.slf4j.Logger;

/** Every costume set shipped in assets/plusultra/costume/sets.json. Works on both client and server. */
public final class CostumeSets {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static Map<String, Info> sets;

    /** @param texture file name (without .png) in textures/costume */
    public record Info(String id, String name, String texture, boolean head, boolean chest, boolean legs, boolean feet) {
        public boolean has(EquipmentSlot slot) {
            return switch (slot) {
                case HEAD -> head;
                case CHEST -> chest;
                case LEGS -> legs;
                case FEET -> feet;
                default -> false;
            };
        }
    }

    private CostumeSets() {}

    public static synchronized Map<String, Info> all() {
        if (sets == null) sets = load();
        return sets;
    }

    private static Map<String, Info> load() {
        Map<String, Info> out = new LinkedHashMap<>();
        try (InputStream in = CostumeSets.class.getResourceAsStream("/assets/plusultra/costume/sets.json")) {
            if (in == null) {
                LOGGER.error("Plus Ultra: costume manifest not found");
                return Collections.unmodifiableMap(out);
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, com.google.gson.JsonElement> e : root.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                out.put(e.getKey(), new Info(e.getKey(), o.get("name").getAsString(), o.get("texture").getAsString(),
                        o.get("head").getAsBoolean(), o.get("chest").getAsBoolean(),
                        o.get("legs").getAsBoolean(), o.get("feet").getAsBoolean()));
            }
        } catch (IOException | RuntimeException ex) {
            LOGGER.error("Plus Ultra: failed to read the costume manifest", ex);
        }
        return Collections.unmodifiableMap(out);
    }
}
