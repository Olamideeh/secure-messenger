
package com.secure.messenger.dto;

import com.secure.messenger.enums.DeliveryPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record EncryptedDevicePayloadRequest(

        @NotNull
        UUID recipientDeviceId,

        @NotNull
        DeliveryPurpose deliveryPurpose,

        @NotNull
        @Size(min = 1, max = 10485760)
        byte[] ciphertext,

        @NotBlank
        @Size(max = 50)
        String encryptionProtocol,

        @NotBlank
        @Size(max = 50)
        String protocolVersion

) {
}
