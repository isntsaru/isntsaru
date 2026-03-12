package com.soarclient.management.websocket;

import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.soarclient.logger.SoarLogger;
import com.soarclient.management.websocket.client.SoarWebSocketClient;
import com.soarclient.management.websocket.packet.SoarPacket;
import com.soarclient.utils.HttpUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

public class WebSocketManager {

    private static final long POLL_INTERVAL_MS = 1_000L;
    private static final long INITIAL_RETRY_DELAY_MS = 10_000L;
    private static final long MAX_RETRY_DELAY_MS = 60_000L;

    private final MinecraftClient client = MinecraftClient.getInstance();
    private GameProfile gameProfile;
    private SoarWebSocketClient webSocket;
    private boolean connecting;
    private long nextRetryAt;
    private long retryDelayMs = INITIAL_RETRY_DELAY_MS;

    public WebSocketManager() {
        Thread thread = new Thread("Websocket Thread") {
            @Override
            public void run() {
                while (true) {
                    try {
                        Thread.sleep(POLL_INTERVAL_MS);
                    } catch (InterruptedException ignored) {
                    }

                    tickConnection();
                }
            }
        };
        thread.setDaemon(true);
        thread.start();
    }

    private synchronized void tickConnection() {
        GameProfile currentProfile = client.getGameProfile();
        if (currentProfile == null) {
            return;
        }

        if (gameProfile != null && !gameProfile.equals(currentProfile)) {
            gameProfile = currentProfile;
            resetBackoff();
            disconnectCurrentSocket();
        } else if (gameProfile == null) {
            gameProfile = currentProfile;
        }

        if (webSocket != null && webSocket.isOpen()) {
            return;
        }

        if (webSocket != null && webSocket.isClosed()) {
            webSocket = null;
        }

        if (connecting || System.currentTimeMillis() < nextRetryAt) {
            return;
        }

        connect(currentProfile);
    }

    private void connect(GameProfile currentProfile) {
        Session session = client.getSession();
        if (session == null || session.getUuidOrNull() == null || currentProfile.getId() == null) {
            scheduleRetry();
            return;
        }

        connecting = true;

        JsonObject postObject = new JsonObject();
        postObject.addProperty("accessToken", session.getAccessToken());
        postObject.addProperty("selectedProfile", session.getUuidOrNull().toString().replace("-", ""));
        postObject.addProperty("serverId", "cbd2c3f65d7ba5cceba0cc9647ff9a85c371f4");
        HttpUtils.postJson("https://sessionserver.mojang.com/session/minecraft/join", postObject);

        Map<String, String> headers = new HashMap<>();
        headers.put("name", currentProfile.getName());
        headers.put("uuid", currentProfile.getId().toString().replace("-", ""));

        try {
            webSocket = new SoarWebSocketClient(headers, this::onConnected, this::onDisconnected);
            webSocket.connect();
        } catch (URISyntaxException e) {
            connecting = false;
            scheduleRetry();
            SoarLogger.error("API", "Could not initialize WebSocket client", e);
        }
    }

    private synchronized void onConnected() {
        connecting = false;
        retryDelayMs = INITIAL_RETRY_DELAY_MS;
        nextRetryAt = 0L;
    }

    private synchronized void onDisconnected() {
        if (!connecting && System.currentTimeMillis() < nextRetryAt) {
            return;
        }

        connecting = false;
        scheduleRetry();
    }

    private void scheduleRetry() {
        nextRetryAt = System.currentTimeMillis() + retryDelayMs;
        retryDelayMs = Math.min(MAX_RETRY_DELAY_MS, retryDelayMs * 2);
    }

    private void resetBackoff() {
        connecting = false;
        nextRetryAt = 0L;
        retryDelayMs = INITIAL_RETRY_DELAY_MS;
    }

    private void disconnectCurrentSocket() {
        SoarWebSocketClient socket = webSocket;
        webSocket = null;
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }

    public synchronized void send(SoarPacket packet) {
        if (webSocket != null && webSocket.isOpen()) {
            webSocket.send(packet.toJson().toString());
        }
    }
}
