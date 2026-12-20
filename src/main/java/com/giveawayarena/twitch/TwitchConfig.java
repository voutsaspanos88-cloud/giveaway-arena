package com.giveawayarena.twitch;

import com.giveawayarena.GiveawayArena;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Stored in config/giveaway_arena.json. */
public final class TwitchConfig {
    /** Twitch channel to read chat from (without #). */
    public String channel = "";
    /** Connect automatically when the server starts. */
    public boolean auto_connect = false;
    /** Show "[Twitch] name joined as X" in Minecraft chat. */
    public boolean announce_joins = false;
    /** Optional. Leave both empty for an anonymous read-only connection. */
    public String bot_nick = "";
    public String oauth_token = "";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("giveaway_arena.json");
    }

    public static TwitchConfig load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    TwitchConfig c = GSON.fromJson(r, TwitchConfig.class);
                    if (c != null) return c;
                }
            }
        } catch (Exception e) {
            GiveawayArena.LOGGER.warn("Could not read {}: {}", p, e.getMessage());
        }
        TwitchConfig fresh = new TwitchConfig();
        fresh.save();
        return fresh;
    }

    public void save() {
        try (Writer w = Files.newBufferedWriter(path())) {
            GSON.toJson(this, w);
        } catch (Exception e) {
            GiveawayArena.LOGGER.warn("Could not write config: {}", e.getMessage());
        }
    }
}
