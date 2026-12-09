
package com.secure.messenger.controller;

import com.secure.messenger.dto.MessageHistoryResponse;
import com.secure.messenger.service.MessageHistoryService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/conversations")
public class MessageHistoryController {

    private final MessageHistoryService messageHistoryService;

    public MessageHistoryController(
            MessageHistoryService messageHistoryService
    ) {
        this.messageHistoryService = messageHistoryService;
    }

    @GetMapping("/{conversationId}/messages")
    public ResponseEntity<MessageHistoryResponse> getConversationHistory(
            @PathVariable UUID conversationId,
            @RequestParam UUID deviceId,
            @RequestParam(defaultValue = "30") Integer limit,
            @RequestParam(required = false) String before
    ) {

        MessageHistoryResponse response =
                messageHistoryService.getConversationHistory(
                        conversationId,
                        deviceId,
                        limit,
                        before
                );

        return ResponseEntity.ok(response);
    }
}
