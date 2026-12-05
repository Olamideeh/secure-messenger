
package com.secure.messenger.service;

import com.secure.messenger.dto.SendMessageRequest;
import com.secure.messenger.dto.EditMessageRequest;
import com.secure.messenger.dto.EncryptedDevicePayloadRequest;

import com.secure.messenger.entity.*;
import com.secure.messenger.enums.*;
import com.secure.messenger.repository.*;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class MessageService {

    private final MessageRepository messageRepository;
    private final MessageDeliveryRepository messageDeliveryRepository;
    private final DeviceRepository deviceRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationMemberRepository conversationMemberRepository;

    public MessageService(
            MessageRepository messageRepository,
            MessageDeliveryRepository messageDeliveryRepository,
            DeviceRepository deviceRepository,
            ConversationRepository conversationRepository,
            ConversationMemberRepository conversationMemberRepository
    ) {
        this.messageRepository = messageRepository;
        this.messageDeliveryRepository = messageDeliveryRepository;
        this.deviceRepository = deviceRepository;
        this.conversationRepository = conversationRepository;
        this.conversationMemberRepository = conversationMemberRepository;
    }

    // =========================================================
    // CREATE MESSAGE
    // =========================================================

    @Transactional
    public Message createMessage(SendMessageRequest request) {

        UUID authenticatedUserId = getAuthenticatedUserId();

        // 1. Verify sender device.
        Device senderDevice = deviceRepository
                .findByIdAndUser_IdAndStatus(
                        request.senderDeviceId(),
                        authenticatedUserId,
                        DeviceStatus.ACTIVE
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Sender device is not active or does not belong to you"
                ));

        // 2. Find conversation.
        Conversation conversation = conversationRepository
                .findById(request.conversationId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Conversation not found"
                ));

        // 3. Verify active membership.
        verifyActiveMembership(conversation.getId(), authenticatedUserId);

        // 4. Calculate request fingerprint.
        byte[] fingerprint = calculateFingerprint(request);

        // 5. Check idempotency.
        Optional<Message> existingMessage =
                messageRepository.findBySenderDevice_IdAndIdempotencyKey(
                        senderDevice.getId(),
                        request.idempotencyKey()
                );

        if (existingMessage.isPresent()) {

            Message existing = existingMessage.get();

            if (!MessageDigest.isEqual(
                    existing.getRequestFingerprint(),
                    fingerprint
            )) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Idempotency key was reused with different content"
                );
            }

            return existing;
        }

        // 6. Derive authorized delivery targets.
        Map<UUID, DeliveryPurpose> expectedTargets =
                getExpectedDeliveryTargets(
                        conversation.getId(),
                        authenticatedUserId,
                        senderDevice.getId()
                );

        // 7. Validate delivery targets.
        validateDeliveryTargets(
                request.deliveries(),
                expectedTargets
        );

        // 8. Create logical message.
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        Message message = new Message();

        message.setConversation(conversation);
        message.setSenderDevice(senderDevice);
        message.setIdempotencyKey(request.idempotencyKey());
        message.setRequestFingerprint(fingerprint);
        message.setMessageType(request.messageType());
        message.setCreatedAt(now);
        message.setEditDeadline(now.plusMinutes(15));
        message.setEditVersion(1);

        message = messageRepository.saveAndFlush(message);

        // 9. Create encrypted deliveries.
        List<MessageDelivery> deliveries = new ArrayList<>();

        for (EncryptedDevicePayloadRequest payload : request.deliveries()) {

            Device recipientDevice = findActiveAuthorizedDevice(
                    payload.recipientDeviceId(),
                    conversation.getId(),
                    authenticatedUserId
            );

            MessageDelivery delivery = createDelivery(
                    message,
                    recipientDevice,
                    payload,
                    1,
                    now
            );

            deliveries.add(delivery);
        }

        messageDeliveryRepository.saveAll(deliveries);

        return message;
    }

    // =========================================================
    // EDIT MESSAGE
    // =========================================================

    @Transactional
    public Message editMessage(
            UUID messageId,
            EditMessageRequest request
    ) {

        UUID authenticatedUserId = getAuthenticatedUserId();

        // 1. Validate request.
        if (request == null ||
                request.deliveries() == null ||
                request.deliveries().isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Encrypted deliveries are required"
            );
        }

        // 2. Lock message to prevent simultaneous edits.
        Message message = messageRepository
                .findByIdForUpdate(messageId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Message not found"
                ));

        // 3. Verify original sender.
        UUID originalSenderId = message.getSenderDevice()
                .getUser()
                .getId();

        if (!originalSenderId.equals(authenticatedUserId)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the original sender can edit this message"
            );
        }

        // 4. Prevent editing deleted messages.
        if (message.getDeletedForEveryoneAt() != null) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Deleted messages cannot be edited"
            );
        }

        // 5. Verify active conversation membership.
        UUID conversationId = message.getConversation().getId();

        verifyActiveMembership(
                conversationId,
                authenticatedUserId
        );

        // 6. Enforce the editing deadline.
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        if (now.isAfter(message.getEditDeadline())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The message editing deadline has expired"
            );
        }

        // 7. Calculate next version.
        Integer currentVersion = message.getEditVersion();

        if (currentVersion == null || currentVersion < 1 ||
                currentVersion == Integer.MAX_VALUE) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invalid or exhausted message version"
            );
        }

        int nextVersion = currentVersion + 1;

        // 8. Find currently authorized delivery targets.
        Map<UUID, DeliveryPurpose> expectedTargets =
                getExpectedDeliveryTargets(
                        conversationId,
                        authenticatedUserId,
                        message.getSenderDevice().getId()
                );

        // 9. Validate new encrypted payloads.
        validateDeliveryTargets(
                request.deliveries(),
                expectedTargets
        );

        // 10. Retrieve old version deliveries.
        List<MessageDelivery> oldDeliveries =
                messageDeliveryRepository
                        .findAllByMessage_IdAndMessageVersion(
                                message.getId(),
                                currentVersion
                        );

        // 11. Supersede deliveries that have not been delivered.
        for (MessageDelivery oldDelivery : oldDeliveries) {

            DeliveryStatus status = oldDelivery.getStatus();

            if (status == DeliveryStatus.PENDING ||
                    status == DeliveryStatus.FAILED) {

                oldDelivery.setStatus(DeliveryStatus.SUPERSEDED);
                oldDelivery.setNextAttemptAt(null);
            }
        }

        messageDeliveryRepository.saveAll(oldDeliveries);

        // 12. Update logical message version.
        message.setEditVersion(nextVersion);
        message.setEditedAt(now);

        messageRepository.save(message);

        // 13. Create new versioned encrypted deliveries.
        List<MessageDelivery> newDeliveries = new ArrayList<>();

        for (EncryptedDevicePayloadRequest payload : request.deliveries()) {

            Device recipientDevice = findActiveAuthorizedDevice(
                    payload.recipientDeviceId(),
                    conversationId,
                    authenticatedUserId
            );

            MessageDelivery delivery = createDelivery(
                    message,
                    recipientDevice,
                    payload,
                    nextVersion,
                    now
            );

            newDeliveries.add(delivery);
        }

        messageDeliveryRepository.saveAll(newDeliveries);

        return message;
    }

    // =========================================================
    // CREATE DELIVERY RECORD
    // =========================================================

    private MessageDelivery createDelivery(
            Message message,
            Device recipientDevice,
            EncryptedDevicePayloadRequest payload,
            int messageVersion,
            OffsetDateTime now
    ) {

        MessageDelivery delivery = new MessageDelivery();

        delivery.setMessage(message);
        delivery.setRecipientDevice(recipientDevice);
        delivery.setMessageVersion(messageVersion);
        delivery.setDeliveryPurpose(payload.deliveryPurpose());
        delivery.setCiphertext(payload.ciphertext());
        delivery.setEncryptionProtocol(payload.encryptionProtocol());
        delivery.setProtocolVersion(payload.protocolVersion());
        delivery.setStatus(DeliveryStatus.PENDING);
        delivery.setAttemptCount(0);
        delivery.setCreatedAt(now);

        return delivery;
    }

    // =========================================================
    // FIND EXPECTED DELIVERY TARGETS
    // =========================================================

    private Map<UUID, DeliveryPurpose> getExpectedDeliveryTargets(
            UUID conversationId,
            UUID senderUserId,
            UUID senderDeviceId
    ) {

        Map<UUID, DeliveryPurpose> targets = new HashMap<>();

        List<ConversationMember> members =
                conversationMemberRepository
                        .findByConversation_IdAndLeftAtIsNull(
                                conversationId
                        );

        for (ConversationMember member : members) {

            UUID memberUserId = member.getUser().getId();

            List<Device> activeDevices =
                    deviceRepository.findAllByUser_IdAndStatus(
                            memberUserId,
                            DeviceStatus.ACTIVE
                    );

            for (Device device : activeDevices) {

                if (memberUserId.equals(senderUserId)) {

                    // Sender's other active devices.
                    if (!device.getId().equals(senderDeviceId)) {

                        targets.put(
                                device.getId(),
                                DeliveryPurpose.SENDER_SYNC
                        );
                    }

                } else {

                    // Other conversation members' devices.
                    targets.put(
                            device.getId(),
                            DeliveryPurpose.RECIPIENT
                    );
                }
            }
        }

        if (targets.isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No eligible delivery devices found"
            );
        }

        return targets;
    }

    // =========================================================
    // VALIDATE DELIVERY TARGETS
    // =========================================================

    private void validateDeliveryTargets(
            List<EncryptedDevicePayloadRequest> deliveries,
            Map<UUID, DeliveryPurpose> expectedTargets
    ) {

        if (deliveries == null || deliveries.isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Encrypted deliveries are required"
            );
        }

        Set<UUID> receivedDeviceIds = new HashSet<>();

        for (EncryptedDevicePayloadRequest payload : deliveries) {

            UUID deviceId = payload.recipientDeviceId();

            if (!receivedDeviceIds.add(deviceId)) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Duplicate delivery device"
                );
            }

            DeliveryPurpose expectedPurpose =
                    expectedTargets.get(deviceId);

            if (expectedPurpose == null) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Delivery target is not authorized"
                );
            }

            if (expectedPurpose != payload.deliveryPurpose()) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Invalid delivery purpose for device"
                );
            }
        }

        if (!receivedDeviceIds.equals(expectedTargets.keySet())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Encrypted payloads are missing for one or more active devices"
            );
        }
    }

    // =========================================================
    // FIND AUTHORIZED ACTIVE DEVICE
    // =========================================================

    private Device findActiveAuthorizedDevice(
            UUID deviceId,
            UUID conversationId,
            UUID senderUserId
    ) {

        UUID deviceOwnerId = findDeviceOwner(
                deviceId,
                conversationId,
                senderUserId
        );

        return deviceRepository
                .findByIdAndUser_IdAndStatus(
                        deviceId,
                        deviceOwnerId,
                        DeviceStatus.ACTIVE
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Invalid recipient device"
                ));
    }

    private UUID findDeviceOwner(
            UUID deviceId,
            UUID conversationId,
            UUID senderUserId
    ) {

        List<ConversationMember> members =
                conversationMemberRepository
                        .findByConversation_IdAndLeftAtIsNull(
                                conversationId
                        );

        for (ConversationMember member : members) {

            UUID userId = member.getUser().getId();

            List<Device> activeDevices =
                    deviceRepository.findAllByUser_IdAndStatus(
                            userId,
                            DeviceStatus.ACTIVE
                    );

            boolean ownsDevice = activeDevices.stream()
                    .anyMatch(device -> device.getId().equals(deviceId));

            if (ownsDevice) {
                return userId;
            }
        }

        throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Device does not belong to an active conversation member"
        );
    }

    // =========================================================
    // VERIFY CONVERSATION MEMBERSHIP
    // =========================================================

    private void verifyActiveMembership(
            UUID conversationId,
            UUID userId
    ) {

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
    }

    // =========================================================
    // AUTHENTICATED USER
    // =========================================================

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

    // =========================================================
    // REQUEST FINGERPRINT
    // =========================================================

    private byte[] calculateFingerprint(SendMessageRequest request) {

        try {

            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            updateString(digest, request.conversationId().toString());
            updateString(digest, request.senderDeviceId().toString());
            updateString(digest, request.messageType().name());

            List<EncryptedDevicePayloadRequest> sortedDeliveries =
                    new ArrayList<>(request.deliveries());

            sortedDeliveries.sort(
                    Comparator.comparing(
                            (EncryptedDevicePayloadRequest p) ->
                                    p.recipientDeviceId().toString()
                    ).thenComparing(
                            p -> p.deliveryPurpose().name()
                    )
            );

            digest.update(
                    ByteBuffer.allocate(4)
                            .putInt(sortedDeliveries.size())
                            .array()
            );

            for (EncryptedDevicePayloadRequest delivery : sortedDeliveries) {

                updateString(
                        digest,
                        delivery.recipientDeviceId().toString()
                );

                updateString(
                        digest,
                        delivery.deliveryPurpose().name()
                );

                updateBytes(digest, delivery.ciphertext());

                updateString(
                        digest,
                        delivery.encryptionProtocol()
                );

                updateString(
                        digest,
                        delivery.protocolVersion()
                );
            }

            return digest.digest();

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "SHA-256 is not available",
                    exception
            );
        }
    }

    private void updateString(
            MessageDigest digest,
            String value
    ) {

        updateBytes(
                digest,
                value.getBytes(StandardCharsets.UTF_8)
        );
    }

    private void updateBytes(
            MessageDigest digest,
            byte[] value
    ) {

        digest.update(
                ByteBuffer.allocate(4)
                        .putInt(value.length)
                        .array()
        );

        digest.update(value);
    }
}
