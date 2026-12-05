
package com.secure.messenger.dto;

import com.secure.messenger.enums.MessageType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MessageResponse(
        UUID id,
        UUID conversationId,
        UUID senderDeviceId,
        MessageType messageType,
        OffsetDateTime createdAt,
        OffsetDateTime editDeadline,
        OffsetDateTime editedAt,
        Integer editVersion
) {
}
