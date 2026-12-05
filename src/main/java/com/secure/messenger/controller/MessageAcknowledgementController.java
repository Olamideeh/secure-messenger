
package com.secure.messenger.controller;

import com.secure.messenger.dto.DeviceAcknowledgementRequest;
import com.secure.messenger.entity.MessageDelivery;
import com.secure.messenger.service.MessageAcknowledgementService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/message-deliveries")
public class MessageAcknowledgementController {

    private final MessageAcknowledgementService acknowledgementService;

    public MessageAcknowledgementController(
            MessageAcknowledgementService acknowledgementService
    ) {
        this.acknowledgementService = acknowledgementService;
    }

    // Recipient confirms message delivery.
    @PostMapping("/{deliveryId}/delivered")
    public ResponseEntity<Void> acknowledgeDelivered(
            @PathVariable UUID deliveryId,
            @Valid @RequestBody DeviceAcknowledgementRequest request
    ) {

        acknowledgementService.acknowledgeDelivered(
                deliveryId,
                request
        );

        return ResponseEntity.noContent().build();
    }

    // Recipient confirms message was read.
    @PostMapping("/{deliveryId}/read")
    public ResponseEntity<Void> acknowledgeRead(
            @PathVariable UUID deliveryId,
            @Valid @RequestBody DeviceAcknowledgementRequest request
    ) {

        acknowledgementService.acknowledgeRead(
                deliveryId,
                request
        );

        return ResponseEntity.noContent().build();
    }
}
