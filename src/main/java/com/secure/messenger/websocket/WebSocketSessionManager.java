
package com.secure.messenger.websocket;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WebSocketSessionManager {

    private final Map<UUID, WebSocketSession> sessions =
            new ConcurrentHashMap<>();

    public void register(
            UUID deviceId,
            WebSocketSession session
    ) {
        sessions.put(deviceId, session);
    }

    public WebSocketSession getSession(UUID deviceId) {
        WebSocketSession session = sessions.get(deviceId);

        if (session == null || !session.isOpen()) {
            return null;
        }

        return session;
    }

    public void remove(UUID deviceId, String sessionId) {

        sessions.computeIfPresent(deviceId, (key, existingSession) -> {

            if (existingSession.getId().equals(sessionId)) {
                return null;
            }

            return existingSession;
        });
    }

    public Collection<WebSocketSession> getAllSessions() {
        return sessions.values();
    }
}
