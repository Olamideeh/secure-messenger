
package com.secure.messenger.dto;

import com.secure.messenger.enums.MessageDeliveryStatus;

import java.util.UUID;

public record MessageDeliveryStatusResponse(
        UUID messageId,
        MessageDeliveryStatus status
) {
}
