
package com.secure.messenger.dto;

import com.secure.messenger.enums.DeliveryPurpose;
import com.secure.messenger.enums.DeliveryStatus;
import com.secure.messenger.enums.MessageType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MessageHistoryItemResponse(
        UUID id,
        UUID conversationId,
        UUID senderUserId,
        UUID senderDeviceId,
        MessageType messageType,
        OffsetDateTime createdAt,
        OffsetDateTime editedAt,
        Integer editVersion,
        DeliveryPurpose deliveryPurpose,
        byte[] ciphertext,
        String encryptionProtocol,
        String protocolVersion,
        DeliveryStatus deliveryStatus
) {
}
