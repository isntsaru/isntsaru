package com.soarclient.management.websocket.client;

import java.net.ConnectException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Map;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.soarclient.logger.SoarLogger;
import com.soarclient.management.websocket.handler.WebSocketHandler;
import com.soarclient.management.websocket.handler.impl.HypixelStatsHandler;
import com.soarclient.management.websocket.handler.impl.SoarUserHandler;
import com.soarclient.utils.JsonUtils;

public class SoarWebSocketClient extends WebSocketClient {

	private final Map<String, WebSocketHandler> handlers = new HashMap<>();
	private final Gson gson = new Gson();
	private final Runnable openTask;
	private final Runnable closeTask;

	public SoarWebSocketClient(Map<String, String> headers, Runnable openTask, Runnable closeTask) throws URISyntaxException {
		super(new URI("ws://localhost:8080/websocket"), headers);
		this.openTask = openTask;
		this.closeTask = closeTask;
		initializeHandlers();
	}

    private void initializeHandlers() {
    	register("sc-hypixel-stats", new HypixelStatsHandler());
    	register("sc-soar-user", new SoarUserHandler());
    }
    
	@Override
	public void onOpen(ServerHandshake handshakedata) {
		SoarLogger.info("API", "WebSocket connection opened");
		openTask.run();
	}

	@Override
	public void onMessage(String message) {
		JsonObject jsonObject = gson.fromJson(message, JsonObject.class);
		String type = JsonUtils.getStringProperty(jsonObject, "type", "");

		WebSocketHandler handler = handlers.get(type);
		if (handler != null) {
			handler.handle(jsonObject);
		} else {
			SoarLogger.warn("API", "No handler found for message type: " + type);
		}
	}

	@Override
	public void onClose(int code, String reason, boolean remote) {
		if (reason == null || !reason.contains("Connection refused")) {
			SoarLogger.info("API", "WebSocket connection closed: " + reason);
		}
		closeTask.run();
	}

	@Override
	public void onError(Exception ex) {
		if (isConnectionRefused(ex)) {
			SoarLogger.warn("API", "WebSocket backend unavailable, retrying with backoff");
			if (!isOpen()) {
				closeTask.run();
			}
			return;
		}

		SoarLogger.error("API", "WebSocket error occurred", ex);
	}

	private void register(String type, WebSocketHandler handler) {
		handlers.put(type, handler);
	}

	private boolean isConnectionRefused(Throwable throwable) {
		while (throwable != null) {
			if (throwable instanceof ConnectException) {
				return true;
			}
			throwable = throwable.getCause();
		}
		return false;
	}
}