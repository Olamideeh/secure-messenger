
package com.secure.messenger.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record DeviceAcknowledgementRequest(

        @NotNull
        UUID deviceId

) {
}
