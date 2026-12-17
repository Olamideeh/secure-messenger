
package com.secure.messenger.websocket;

import tools.jackson.databind.ObjectMapper;
import com.secure.messenger.entity.MessageDelivery;
import com.secure.messenger.websocket.WebSocketSessionManager;
import com.secure.messenger.websocket.WebSocketMessageEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Base64;

@Service
public class WebSocketMessageDeliveryService {

    private static final Logger log =
            LoggerFactory.getLogger(WebSocketMessageDeliveryService.class);

    private final WebSocketSessionManager sessionManager;
    private final ObjectMapper objectMapper;

    public WebSocketMessageDeliveryService(
            WebSocketSessionManager sessionManager,
            ObjectMapper objectMapper
    ) {
        this.sessionManager = sessionManager;
        this.objectMapper = objectMapper;
    }

    public boolean deliver(MessageDelivery delivery) {

        var recipientDevice = delivery.getRecipientDevice();

        WebSocketSession session =
                sessionManager.getSession(recipientDevice.getId());

        if (session == null) {
            return false;
        }

        var message = delivery.getMessage();

        WebSocketMessageEvent event = new WebSocketMessageEvent(
                "MESSAGE",
                message.getId(),
                message.getConversation().getId(),
                message.getSenderDevice().getId(),
                recipientDevice.getId(),
                delivery.getMessageVersion(),
                delivery.getDeliveryPurpose().name(),
                Base64.getEncoder().encodeToString(
                        delivery.getCiphertext()
                ),
                delivery.getEncryptionProtocol(),
                delivery.getProtocolVersion(),
                delivery.getCreatedAt()
        );

        try {
            String payload = objectMapper.writeValueAsString(event);

            synchronized (session) {

                if (!session.isOpen()) {
                    return false;
                }

                session.sendMessage(new TextMessage(payload));
            }

            return true;

        } catch (IOException exception) {

            log.warn(
                    "WebSocket delivery failed for device {}",
                    recipientDevice.getId(),
                    exception
            );

            try {
                session.close();
            } catch (IOException closeException) {
                log.debug(
                        "Could not close failed WebSocket session",
                        closeException
                );
            }

            sessionManager.remove(
                    recipientDevice.getId(),
                    session.getId()
            );

            return false;
        }
    }
}
