
package com.secure.messenger.dto;

import com.secure.messenger.enums.MessageType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record SendMessageRequest(

        @NotNull
        UUID conversationId,

        @NotNull
        UUID senderDeviceId,

        @NotNull
        UUID idempotencyKey,

        @NotNull
        MessageType messageType,

        @NotEmpty
        @Size(max = 100)
        List<@Valid EncryptedDevicePayloadRequest> deliveries

) {
}
