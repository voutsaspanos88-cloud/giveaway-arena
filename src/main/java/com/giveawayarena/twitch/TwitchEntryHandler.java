package com.giveawayarena.twitch;

import com.giveawayarena.GiveawayArena;
import com.giveawayarena.game.GiveawayManager;
import com.giveawayarena.game.GiveawayManager.JoinResult;
import com.giveawayarena.game.Msg;
import net.minecraft.server.MinecraftServer;

/** Turns "!join <mcname>" and "!leave" chat lines into entries. */
final class TwitchEntryHandler {
    private TwitchEntryHandler() {}

    /** Called on the Twitch thread; hops onto the server thread before touching game state. */
    static void handle(MinecraftServer server, TwitchChatClient.ChatMessage msg, boolean announce) {
        String[] parts = msg.text().trim().split("\\s+");
        if (parts.length == 0) return;
        String cmd = parts[0].toLowerCase();

        if (cmd.equals("!join") && parts.length >= 2) {
            String name = parts[1];
            server.execute(() -> {
                JoinResult r = GiveawayManager.joinFromTwitch(msg.user(), name);
                if (announce && (r == JoinResult.ADDED || r == JoinResult.UPDATED)) {
                    Msg.broadcast(server, Msg.gray("[Twitch] " + msg.user() + " joined as " + name
                            + " (" + GiveawayManager.entrantCount() + " entered)"));
                }
                GiveawayArena.LOGGER.debug("Twitch !join {} -> {}: {}", msg.user(), name, r);
            });
        } else if (cmd.equals("!leave")) {
            server.execute(() -> GiveawayManager.leaveTwitch(msg.user()));
        }
    }
}
