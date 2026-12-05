
package com.secure.messenger.controller;

import com.secure.messenger.dto.EditMessageRequest;
import com.secure.messenger.dto.MessageResponse;
import com.secure.messenger.dto.SendMessageRequest;
import com.secure.messenger.entity.Message;
import com.secure.messenger.service.MessageService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/messages")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    // Send a new encrypted message.
    @PostMapping
    public ResponseEntity<MessageResponse> sendMessage(
            @Valid @RequestBody SendMessageRequest request
    ) {

        Message message = messageService.createMessage(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(toResponse(message));
    }

    // Edit an existing encrypted message.
    @PatchMapping("/{messageId}")
    public ResponseEntity<MessageResponse> editMessage(
            @PathVariable UUID messageId,
            @Valid @RequestBody EditMessageRequest request
    ) {

        Message message = messageService.editMessage(
                messageId,
                request
        );

        return ResponseEntity.ok(toResponse(message));
    }

    private MessageResponse toResponse(Message message) {

        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getSenderDevice().getId(),
                message.getMessageType(),
                message.getCreatedAt(),
                message.getEditDeadline(),
                message.getEditedAt(),
                message.getEditVersion()
        );
    }
}
