package com.giveawayarena.twitch;

import com.giveawayarena.GiveawayArena;
import com.giveawayarena.game.Msg;
import net.minecraft.server.MinecraftServer;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

public final class TwitchService {
    private static final Pattern CHANNEL = Pattern.compile("^[a-z0-9_]{3,25}$");

    private static TwitchChatClient client;
    private static String channel = "";

    private TwitchService() {}

    public static boolean isConnected() { return client != null && client.isRunning(); }
    public static String channel() { return channel; }

    /** channelOverride may be null to use the saved channel. Returns an error message or null. */
    public static String connect(MinecraftServer server, String channelOverride) {
        TwitchConfig cfg = TwitchConfig.load();

        String ch = (channelOverride != null ? channelOverride : cfg.channel);
        ch = ch == null ? "" : ch.trim().toLowerCase(Locale.ROOT).replaceFirst("^#", "");
        if (!CHANNEL.matcher(ch).matches()) {
            return "No valid Twitch channel. Use /giveaway twitch connect <channel>.";
        }
        if (channelOverride != null) {
            cfg.channel = ch;
            cfg.save();
        }

        disconnect();

        String nick;
        String pass;
        boolean hasLogin = cfg.bot_nick != null && !cfg.bot_nick.isBlank()
                && cfg.oauth_token != null && !cfg.oauth_token.isBlank();
        if (hasLogin) {
            nick = cfg.bot_nick.trim().toLowerCase(Locale.ROOT);
            pass = cfg.oauth_token.startsWith("oauth:") ? cfg.oauth_token : "oauth:" + cfg.oauth_token;
        } else {
            nick = "justinfan" + (10000 + ThreadLocalRandom.current().nextInt(80000));
            pass = "SCHMOOPIIE"; // any value works for anonymous read-only
        }

        final boolean announce = cfg.announce_joins;
        channel = ch;
        client = new TwitchChatClient(
                ch, nick, pass,
                msg -> TwitchEntryHandler.handle(server, msg, announce),
                status -> {
                    GiveawayArena.LOGGER.info(status);
                    server.execute(() -> Msg.broadcast(server, Msg.gray("[Twitch] " + status)));
                });
        client.start();
        return null;
    }

    public static void disconnect() {
        if (client != null) {
            client.stop();
            client = null;
        }
    }
}
