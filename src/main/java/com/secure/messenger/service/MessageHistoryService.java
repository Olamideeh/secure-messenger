
package com.secure.messenger.service;

import com.secure.messenger.dto.MessageHistoryItemResponse;
import com.secure.messenger.dto.MessageHistoryResponse;
import com.secure.messenger.entity.Device;
import com.secure.messenger.entity.Message;
import com.secure.messenger.entity.MessageDelivery;
import com.secure.messenger.enums.DeliveryPurpose;
import com.secure.messenger.enums.DeviceStatus;
import com.secure.messenger.repository.ConversationMemberRepository;
import com.secure.messenger.repository.DeviceRepository;
import com.secure.messenger.repository.MessageDeliveryRepository;
import com.secure.messenger.repository.MessageRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MessageHistoryService {

    private static final int DEFAULT_LIMIT = 30;
    private static final int MAX_LIMIT = 100;

    private static final List<DeliveryPurpose> ALLOWED_PURPOSES =
            List.of(
                    DeliveryPurpose.RECIPIENT,
                    DeliveryPurpose.SENDER_SYNC
            );

    private final MessageRepository messageRepository;
    private final MessageDeliveryRepository messageDeliveryRepository;
    private final DeviceRepository deviceRepository;
    private final ConversationMemberRepository conversationMemberRepository;

    public MessageHistoryService(
            MessageRepository messageRepository,
            MessageDeliveryRepository messageDeliveryRepository,
            DeviceRepository deviceRepository,
            ConversationMemberRepository conversationMemberRepository
    ) {
        this.messageRepository = messageRepository;
        this.messageDeliveryRepository = messageDeliveryRepository;
        this.deviceRepository = deviceRepository;
        this.conversationMemberRepository = conversationMemberRepository;
    }

    @Transactional(readOnly = true)
    public MessageHistoryResponse getConversationHistory(
            UUID conversationId,
            UUID deviceId,
            Integer requestedLimit,
            String before
    ) {

        UUID userId = getAuthenticatedUserId();

        int limit = requestedLimit == null
                ? DEFAULT_LIMIT
                : requestedLimit;

        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Limit must be between 1 and 100"
            );
        }

        // Verify that this device is active and belongs to the user.
        Device device = deviceRepository
                .findByIdAndUser_IdAndStatus(
                        deviceId,
                        userId,
                        DeviceStatus.ACTIVE
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Device is not active or does not belong to you"
                ));

        // Verify active conversation membership.
        boolean activeMember =
                conversationMemberRepository
                        .existsByConversation_IdAndUser_IdAndLeftAtIsNull(
                                conversationId,
                                userId
                        );

        if (!activeMember) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not an active member of this conversation"
            );
        }

        // Decode the cursor, if supplied.
        Cursor cursor = decodeCursor(before);

        // Fetch one extra record to determine whether another page exists.
        List<Message> fetchedMessages =
                messageRepository.findHistoryPage(
                        conversationId,
                        userId,
                        device.getId(),
                        ALLOWED_PURPOSES,
                        cursor == null ? null : cursor.createdAt(),
                        cursor == null ? null : cursor.messageId(),
                        PageRequest.of(0, limit + 1)
                );

        boolean hasMore = fetchedMessages.size() > limit;

        List<Message> pageMessages = new ArrayList<>(
                fetchedMessages.subList(
                        0,
                        Math.min(fetchedMessages.size(), limit)
                )
        );

        if (pageMessages.isEmpty()) {
            return new MessageHistoryResponse(
                    List.of(),
                    null,
                    false
            );
        }

        // The database returns newest to oldest.
        // Preserve the oldest item as the next cursor.
        Message oldestMessage =
                pageMessages.get(pageMessages.size() - 1);

        String nextCursor = hasMore
                ? encodeCursor(
                oldestMessage.getCreatedAt(),
                oldestMessage.getId()
        )
                : null;

        List<UUID> messageIds = pageMessages.stream()
                .map(Message::getId)
                .toList();

        // Fetch only deliveries belonging to the requesting device.
        List<MessageDelivery> deliveries =
                messageDeliveryRepository
                        .findAllByMessage_IdInAndRecipientDevice_IdAndDeliveryPurposeIn(
                                messageIds,
                                device.getId(),
                                ALLOWED_PURPOSES
                        );

        Map<UUID, MessageDelivery> deliveryByMessageId =
                deliveries.stream()
                        .filter(delivery ->
                                delivery.getMessageVersion().equals(
                                        delivery.getMessage().getEditVersion()
                                )
                        )
                        .collect(Collectors.toMap(
                                delivery -> delivery.getMessage().getId(),
                                delivery -> delivery,
                                (first, second) -> first
                        ));

        List<MessageHistoryItemResponse> responseItems =
                new ArrayList<>();

        for (Message message : pageMessages) {

            MessageDelivery delivery =
                    deliveryByMessageId.get(message.getId());

            // The repository query already requires a matching delivery.
            // Keep this defensive check in case data is inconsistent.
            if (delivery == null) {
                continue;
            }

            responseItems.add(
                    new MessageHistoryItemResponse(
                            message.getId(),
                            message.getConversation().getId(),
                            message.getSenderDevice().getUser().getId(),
                            message.getSenderDevice().getId(),
                            message.getMessageType(),
                            message.getCreatedAt(),
                            message.getEditedAt(),
                            message.getEditVersion(),
                            delivery.getDeliveryPurpose(),
                            delivery.getCiphertext(),
                            delivery.getEncryptionProtocol(),
                            delivery.getProtocolVersion(),
                            delivery.getStatus()
                    )
            );
        }

        // Return messages in chronological order for the client.
        Collections.reverse(responseItems);

        return new MessageHistoryResponse(
                responseItems,
                nextCursor,
                hasMore
        );
    }

    private Cursor decodeCursor(String encodedCursor) {

        if (encodedCursor == null || encodedCursor.isBlank()) {
            return null;
        }

        try {
            String decoded = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );

            String[] parts = decoded.split("\\|", -1);

            if (parts.length != 2) {
                throw new IllegalArgumentException();
            }

            OffsetDateTime createdAt =
                    OffsetDateTime.parse(parts[0]);

            UUID messageId = UUID.fromString(parts[1]);

            return new Cursor(createdAt, messageId);

        } catch (RuntimeException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid message history cursor"
            );
        }
    }

    private String encodeCursor(
            OffsetDateTime createdAt,
            UUID messageId
    ) {

        String value = createdAt.toString() + "|" + messageId;

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                        value.getBytes(StandardCharsets.UTF_8)
                );
    }

    private UUID getAuthenticatedUserId() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                authentication.getPrincipal() == null ||
                "anonymousUser".equals(authentication.getPrincipal())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        try {
            return UUID.fromString(authentication.getName());

        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid authenticated user"
            );
        }
    }

    private record Cursor(
            OffsetDateTime createdAt,
            UUID messageId
    ) {
    }
}
