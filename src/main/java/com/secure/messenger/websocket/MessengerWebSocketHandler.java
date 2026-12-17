
package com.secure.messenger.websocket;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.UUID;

@Component
public class MessengerWebSocketHandler extends TextWebSocketHandler {

    private final com.secure.messenger.websocket.WebSocketSessionManager sessionManager;

    public MessengerWebSocketHandler(
            com.secure.messenger.websocket.WebSocketSessionManager sessionManager
    ) {
        this.sessionManager = sessionManager;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {

        UUID deviceId = (UUID) session.getAttributes().get("deviceId");

        if (deviceId == null) {
            try {
                session.close(CloseStatus.NOT_ACCEPTABLE);
            } catch (IOException ignored) {
            }
            return;
        }

        sessionManager.register(deviceId, session);
    }

    @Override
    protected void handleTextMessage(
            WebSocketSession session,
            TextMessage message
    ) {
        // Incoming message processing will be implemented
        // after we define the WebSocket event protocol.
    }

    @Override
    public void afterConnectionClosed(
            WebSocketSession session,
            CloseStatus status
    ) {

        UUID deviceId = (UUID) session.getAttributes().get("deviceId");

        if (deviceId != null) {
            sessionManager.remove(deviceId, session.getId());
        }
    }
}
