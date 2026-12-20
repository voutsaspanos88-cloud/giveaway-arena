package com.giveawayarena;

import com.giveawayarena.command.GiveawayCommands;
import com.giveawayarena.game.GiveawayManager;
import com.giveawayarena.scenario.ScenarioRegistry;
import com.giveawayarena.twitch.TwitchConfig;
import com.giveawayarena.twitch.TwitchService;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GiveawayArena implements ModInitializer {
    public static final String MOD_ID = "giveaway_arena";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ScenarioRegistry.registerDefaults();

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> GiveawayCommands.register(dispatcher));

        ServerTickEvents.END_SERVER_TICK.register(GiveawayManager::tick);

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            TwitchConfig cfg = TwitchConfig.load();
            if (cfg.auto_connect && cfg.channel != null && !cfg.channel.isBlank()) {
                String err = TwitchService.connect(server, null);
                if (err != null) LOGGER.warn(err);
            }
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            TwitchService.disconnect();
            GiveawayManager.stop(server);
        });

        LOGGER.info("Giveaway Arena loaded");
    }
}
