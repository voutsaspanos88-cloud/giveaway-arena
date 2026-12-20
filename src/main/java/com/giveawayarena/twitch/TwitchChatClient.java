package com.giveawayarena.twitch;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Minimal read-only Twitch chat client (IRC over TLS). Runs on its own daemon thread. */
public final class TwitchChatClient {
    public record ChatMessage(String user, String text) {}

    private static final String HOST = "irc.chat.twitch.tv";
    private static final int PORT = 6697;

    private final String channel;
    private final String nick;
    private final String pass;
    private final Consumer<ChatMessage> onMessage;
    private final Consumer<String> onStatus;

    private volatile boolean running;
    private volatile SSLSocket socket;
    private Thread thread;

    public TwitchChatClient(String channel, String nick, String pass,
                            Consumer<ChatMessage> onMessage, Consumer<String> onStatus) {
        this.channel = channel;
        this.nick = nick;
        this.pass = pass;
        this.onMessage = onMessage;
        this.onStatus = onStatus;
    }

    public boolean isRunning() { return running; }

    public void start() {
        running = true;
        thread = new Thread(this::loop, "GiveawayArena-Twitch");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
        closeQuietly();
        if (thread != null) thread.interrupt();
    }

    private void loop() {
        int backoffSeconds = 2;
        while (running) {
            try {
                runSession();
                backoffSeconds = 2;
            } catch (Exception e) {
                if (running) onStatus.accept("Twitch connection lost (" + e.getMessage() + "), retrying...");
            }
            if (!running) break;
            try {
                Thread.sleep(backoffSeconds * 1000L);
            } catch (InterruptedException ie) {
                break;
            }
            backoffSeconds = Math.min(backoffSeconds * 2, 60);
        }
    }

    private void runSession() throws IOException {
        SSLSocket s = (SSLSocket) SSLSocketFactory.getDefault().createSocket(HOST, PORT);
        s.setSoTimeout(7 * 60 * 1000); // Twitch pings regularly; silence means a dead link
        socket = s;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
            send(out, "PASS " + pass);
            send(out, "NICK " + nick);
            send(out, "JOIN #" + channel);

            String line;
            while (running && (line = in.readLine()) != null) {
                if (line.startsWith("PING")) {
                    send(out, "PONG :tmi.twitch.tv");
                } else {
                    handle(line);
                }
            }
        } finally {
            closeQuietly();
        }
    }

    private void handle(String line) {
        if (line.contains("Login authentication failed") || line.contains("Improperly formatted auth")) {
            onStatus.accept("Twitch rejected the login. Set bot_nick and oauth_token in config/giveaway_arena.json.");
            running = false;
            return;
        }
        if (line.contains(" 001 ")) {
            onStatus.accept("Connected to Twitch chat: #" + channel);
            return;
        }
        int pm = line.indexOf(" PRIVMSG #");
        if (pm < 0 || line.charAt(0) != ':') return;
        int bang = line.indexOf('!');
        int textStart = line.indexOf(" :", pm);
        if (bang < 1 || textStart < 0) return;
        String user = line.substring(1, bang);
        String text = line.substring(textStart + 2);
        onMessage.accept(new ChatMessage(user, text));
    }

    private void send(BufferedWriter out, String line) throws IOException {
        out.write(line);
        out.write("\r\n");
        out.flush();
    }

    private void closeQuietly() {
        SSLSocket s = socket;
        socket = null;
        if (s != null) {
            try { s.close(); } catch (IOException ignored) { }
        }
    }
}
