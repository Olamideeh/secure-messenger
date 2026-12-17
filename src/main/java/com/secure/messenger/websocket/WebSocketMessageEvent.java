
package com.secure.messenger.websocket;

import java.time.OffsetDateTime;
import java.util.UUID;

public record WebSocketMessageEvent(
        String eventType,
        UUID messageId,
        UUID conversationId,
        UUID senderDeviceId,
        UUID recipientDeviceId,
        Integer messageVersion,
        String deliveryPurpose,
        String ciphertext,
        String encryptionProtocol,
        String protocolVersion,
        OffsetDateTime createdAt
) {
}
