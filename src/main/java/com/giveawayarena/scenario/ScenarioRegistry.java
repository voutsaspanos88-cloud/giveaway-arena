package com.giveawayarena.scenario;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class ScenarioRegistry {
    private static final Map<String, Supplier<Scenario>> FACTORIES = new LinkedHashMap<>();

    private ScenarioRegistry() {}

    public static void register(String id, Supplier<Scenario> factory) {
        FACTORIES.put(id, factory);
    }

    public static void registerDefaults() {
        register("glass_bridge", GlassBridgeScenario::new);
        // Stage 2: door_dash, wipeout, elytra_rush, ...
    }

    public static Scenario create(String id) {
        Supplier<Scenario> f = FACTORIES.get(id);
        return f == null ? null : f.get();
    }

    public static Collection<String> ids() {
        return FACTORIES.keySet();
    }
}
