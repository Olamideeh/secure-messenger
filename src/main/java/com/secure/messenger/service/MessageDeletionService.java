
package com.secure.messenger.service;

import com.secure.messenger.entity.*;
import com.secure.messenger.enums.DeliveryStatus;
import com.secure.messenger.enums.StorageDeleteStatus;

import com.secure.messenger.repository.*;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
public class MessageDeletionService {

    private final MessageRepository messageRepository;
    private final MessageDeliveryRepository deliveryRepository;
    private final MessageAttachmentRepository attachmentRepository;
    private final MessageUserDeletionRepository userDeletionRepository;
    private final ConversationMemberRepository conversationMemberRepository;
    private final UserRepository userRepository;

    public MessageDeletionService(
            MessageRepository messageRepository,
            MessageDeliveryRepository deliveryRepository,
            MessageAttachmentRepository attachmentRepository,
            MessageUserDeletionRepository userDeletionRepository,
            ConversationMemberRepository conversationMemberRepository,
            UserRepository userRepository
    ) {
        this.messageRepository = messageRepository;
        this.deliveryRepository = deliveryRepository;
        this.attachmentRepository = attachmentRepository;
        this.userDeletionRepository = userDeletionRepository;
        this.conversationMemberRepository = conversationMemberRepository;
        this.userRepository = userRepository;
    }

    // =====================================================
    // DELETE FOR ME
    // =====================================================

    @Transactional
    public void deleteForMe(UUID messageId) {

        UUID authenticatedUserId = getAuthenticatedUserId();

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Message not found"
                ));

        UUID conversationId = message.getConversation().getId();

        // The user must belong to this conversation.
        boolean isConversationMember =
                conversationMemberRepository
                        .existsByConversation_IdAndUser_Id(
                                conversationId,
                                authenticatedUserId
                        );

        if (!isConversationMember) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not a member of this conversation"
            );
        }

        // Make the operation idempotent.
        boolean alreadyDeleted =
                userDeletionRepository
                        .findByMessage_IdAndUser_Id(
                                messageId,
                                authenticatedUserId
                        )
                        .isPresent();

        if (alreadyDeleted) {
            return;
        }

        User user = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));

        MessageUserDeletion deletion = new MessageUserDeletion();

        deletion.setMessage(message);
        deletion.setUser(user);
        deletion.setDeletedAt(OffsetDateTime.now(ZoneOffset.UTC));

        userDeletionRepository.save(deletion);
    }

    // =====================================================
    // DELETE FOR EVERYONE
    // =====================================================

    @Transactional
    public void deleteForEveryone(UUID messageId) {

        UUID authenticatedUserId = getAuthenticatedUserId();

        // Lock the message to prevent conflicting operations.
        Message message = messageRepository
                .findByIdForUpdate(messageId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Message not found"
                ));

        // Only the original sender can delete for everyone.
        UUID originalSenderId = message.getSenderDevice()
                .getUser()
                .getId();

        if (!originalSenderId.equals(authenticatedUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the original sender can delete this message"
            );
        }

        // Verify active conversation membership.
        boolean activeMember =
                conversationMemberRepository
                        .existsByConversation_IdAndUser_IdAndLeftAtIsNull(
                                message.getConversation().getId(),
                                authenticatedUserId
                        );

        if (!activeMember) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are no longer an active conversation member"
            );
        }

        // Repeated deletion requests are safe.
        if (message.getDeletedForEveryoneAt() != null) {
            return;
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        User deletingUser = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));

        // 1. Record global deletion.
        message.setDeletedForEveryoneAt(now);
        message.setDeletedByUser(deletingUser);

        messageRepository.save(message);

        // 2. Cancel pending deliveries from every message version.
        Integer currentVersion = message.getEditVersion();

        for (int version = 1; version <= currentVersion; version++) {

            List<MessageDelivery> deliveries =
                    deliveryRepository
                            .findAllByMessage_IdAndMessageVersion(
                                    messageId,
                                    version
                            );

            for (MessageDelivery delivery : deliveries) {

                DeliveryStatus status = delivery.getStatus();

                if (status == DeliveryStatus.PENDING ||
                        status == DeliveryStatus.FAILED) {

                    delivery.setStatus(DeliveryStatus.CANCELLED);
                    delivery.setNextAttemptAt(null);
                }
            }

            deliveryRepository.saveAll(deliveries);
        }

        // 3. Schedule encrypted attachment cleanup.
        List<MessageAttachment> attachments =
                attachmentRepository.findAllByMessage_Id(messageId);

        for (MessageAttachment attachment : attachments) {

            if (attachment.getStorageDeleteStatus()
                    == StorageDeleteStatus.DELETED) {
                continue;
            }

            if (attachment.getStorageDeleteStatus()
                    != StorageDeleteStatus.PENDING) {

                attachment.setStorageDeleteStatus(
                        StorageDeleteStatus.PENDING
                );

                attachment.setStorageDeleteRequestedAt(now);
            }
        }

        attachmentRepository.saveAll(attachments);
    }

    // =====================================================
    // AUTHENTICATED USER
    // =====================================================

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
}
