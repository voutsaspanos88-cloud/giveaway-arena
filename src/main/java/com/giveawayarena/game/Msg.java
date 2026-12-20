package com.giveawayarena.game;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

public final class Msg {
    private Msg() {}

    public static Component gold(String s) { return Component.literal(s).withStyle(ChatFormatting.GOLD); }
    public static Component red(String s) { return Component.literal(s).withStyle(ChatFormatting.RED); }
    public static Component green(String s) { return Component.literal(s).withStyle(ChatFormatting.GREEN); }
    public static Component gray(String s) { return Component.literal(s).withStyle(ChatFormatting.GRAY); }

    public static void broadcast(MinecraftServer server, Component c) {
        server.getPlayerList().broadcastSystemMessage(c, false);
    }
}
