package com.plusultra.client.costume;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.plusultra.PlusUltra;
import com.plusultra.costume.CostumeSets;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;

/** Loads each costume model the first time it is drawn, then keeps it. Unknown or broken sets are remembered. */
public final class CostumeCache {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<String, GeoCostume> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private CostumeCache() {}

    public static GeoCostume get(String setId) {
        if (setId == null || setId.isEmpty()) return null;
        GeoCostume cached = CACHE.get(setId);
        if (cached != null) return cached;
        if (FAILED.contains(setId)) return null;

        CostumeSets.Info info = CostumeSets.all().get(setId); // only known ids ever reach the file lookup
        if (info != null) {
            String path = "/assets/plusultra/costume/" + setId + ".geo.json";
            try (InputStream in = CostumeCache.class.getResourceAsStream(path)) {
                if (in != null) {
                    JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    GeoCostume geo = GeoCostume.parse(root, PlusUltra.id("textures/costume/" + info.texture() + ".png"));
                    CACHE.put(setId, geo);
                    return geo;
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.error("Plus Ultra: failed to load costume {}", setId, e);
            }
        }
        FAILED.add(setId);
        return null;
    }
}
