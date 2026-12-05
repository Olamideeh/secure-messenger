
package com.secure.messenger.service;

import com.secure.messenger.dto.MessageDeliveryStatusResponse;
import com.secure.messenger.entity.Message;
import com.secure.messenger.entity.MessageDelivery;
import com.secure.messenger.enums.DeliveryPurpose;
import com.secure.messenger.enums.DeliveryStatus;
import com.secure.messenger.enums.MessageDeliveryStatus;
import com.secure.messenger.repository.MessageDeliveryRepository;
import com.secure.messenger.repository.MessageRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class MessageDeliveryStatusService {

    private final MessageRepository messageRepository;
    private final MessageDeliveryRepository messageDeliveryRepository;

    public MessageDeliveryStatusService(
            MessageRepository messageRepository,
            MessageDeliveryRepository messageDeliveryRepository
    ) {
        this.messageRepository = messageRepository;
        this.messageDeliveryRepository = messageDeliveryRepository;
    }

    @Transactional(readOnly = true)
    public MessageDeliveryStatusResponse getDeliveryStatus(UUID messageId) {

        UUID authenticatedUserId = getAuthenticatedUserId();

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Message not found"
                ));

        // Only the original sender can retrieve this status.
        UUID senderUserId = message.getSenderDevice()
                .getUser()
                .getId();

        if (!senderUserId.equals(authenticatedUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not authorized to view this message's delivery status"
            );
        }

        // Calculate status using only the current message version.
        List<MessageDelivery> deliveries =
                messageDeliveryRepository.findAllByMessage_IdAndMessageVersion(
                        message.getId(),
                        message.getEditVersion()
                );

        MessageDeliveryStatus status = calculateStatus(deliveries);

        return new MessageDeliveryStatusResponse(
                message.getId(),
                status
        );
    }

    private MessageDeliveryStatus calculateStatus(
            List<MessageDelivery> deliveries
    ) {

        boolean delivered = false;

        for (MessageDelivery delivery : deliveries) {

            // Sender synchronization must not affect recipient status.
            if (delivery.getDeliveryPurpose() != DeliveryPurpose.RECIPIENT) {
                continue;
            }

            if (delivery.getStatus() == DeliveryStatus.READ) {
                return MessageDeliveryStatus.READ;
            }

            if (delivery.getStatus() == DeliveryStatus.DELIVERED) {
                delivered = true;
            }
        }

        if (delivered) {
            return MessageDeliveryStatus.DELIVERED;
        }

        return MessageDeliveryStatus.SENT;
    }

    private UUID getAuthenticatedUserId() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null) {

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
