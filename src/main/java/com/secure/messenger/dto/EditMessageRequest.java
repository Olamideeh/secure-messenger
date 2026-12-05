
package com.secure.messenger.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record EditMessageRequest(

        @NotEmpty
        @Size(max = 100)
        List<@Valid EncryptedDevicePayloadRequest> deliveries

) {
}
