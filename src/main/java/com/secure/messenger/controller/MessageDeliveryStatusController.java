
package com.secure.messenger.controller;

import com.secure.messenger.dto.MessageDeliveryStatusResponse;
import com.secure.messenger.service.MessageDeliveryStatusService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/messages")
public class MessageDeliveryStatusController {

    private final MessageDeliveryStatusService messageDeliveryStatusService;

    public MessageDeliveryStatusController(
            MessageDeliveryStatusService messageDeliveryStatusService
    ) {
        this.messageDeliveryStatusService = messageDeliveryStatusService;
    }

    @GetMapping("/{messageId}/delivery-status")
    public ResponseEntity<MessageDeliveryStatusResponse> getDeliveryStatus(
            @PathVariable UUID messageId
    ) {

        MessageDeliveryStatusResponse response =
                messageDeliveryStatusService.getDeliveryStatus(messageId);

        return ResponseEntity.ok(response);
    }
}
