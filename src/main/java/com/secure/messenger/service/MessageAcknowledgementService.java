
package com.secure.messenger.service;

import com.secure.messenger.dto.DeviceAcknowledgementRequest;
import com.secure.messenger.entity.Device;
import com.secure.messenger.entity.MessageDelivery;
import com.secure.messenger.enums.DeliveryPurpose;
import com.secure.messenger.enums.DeliveryStatus;
import com.secure.messenger.enums.DeviceStatus;
import com.secure.messenger.repository.DeviceRepository;
import com.secure.messenger.repository.MessageDeliveryRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class MessageAcknowledgementService {

    private final MessageDeliveryRepository deliveryRepository;
    private final DeviceRepository deviceRepository;

    public MessageAcknowledgementService(
            MessageDeliveryRepository deliveryRepository,
            DeviceRepository deviceRepository
    ) {
        this.deliveryRepository = deliveryRepository;
        this.deviceRepository = deviceRepository;
    }

    // =====================================================
    // MARK MESSAGE AS DELIVERED
    // =====================================================

    @Transactional
    public MessageDelivery acknowledgeDelivered(
            UUID deliveryId,
            DeviceAcknowledgementRequest request
    ) {

        UUID authenticatedUserId = getAuthenticatedUserId();

        Device device = getActiveDevice(
                request.deviceId(),
                authenticatedUserId
        );

        MessageDelivery delivery = deliveryRepository
                .findByIdForUpdate(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Message delivery not found"
                ));

        validateDeliveryOwnership(delivery, device);

        // A read acknowledgement must never move backwards.
        if (delivery.getStatus() == DeliveryStatus.READ) {
            return delivery;
        }

        if (delivery.getStatus() == DeliveryStatus.DELIVERED) {
            return delivery;
        }

        if (delivery.getStatus() != DeliveryStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This delivery cannot be acknowledged"
            );
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        delivery.setStatus(DeliveryStatus.DELIVERED);
        delivery.setDeliveredAt(now);

        return deliveryRepository.save(delivery);
    }

    // =====================================================
    // MARK MESSAGE AS READ
    // =====================================================

    @Transactional
    public MessageDelivery acknowledgeRead(
            UUID deliveryId,
            DeviceAcknowledgementRequest request
    ) {

        UUID authenticatedUserId = getAuthenticatedUserId();

        Device device = getActiveDevice(
                request.deviceId(),
                authenticatedUserId
        );

        MessageDelivery delivery = deliveryRepository
                .findByIdForUpdate(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Message delivery not found"
                ));

        validateDeliveryOwnership(delivery, device);

        // Repeated read acknowledgements are safe.
        if (delivery.getStatus() == DeliveryStatus.READ) {
            return delivery;
        }

        if (delivery.getStatus() != DeliveryStatus.PENDING &&
                delivery.getStatus() != DeliveryStatus.DELIVERED) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This delivery cannot be marked as read"
            );
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        // Reading also confirms delivery.
        if (delivery.getDeliveredAt() == null) {
            delivery.setDeliveredAt(now);
        }

        delivery.setReadAt(now);
        delivery.setStatus(DeliveryStatus.READ);

        return deliveryRepository.save(delivery);
    }

    // =====================================================
    // VERIFY DEVICE
    // =====================================================

    private Device getActiveDevice(
            UUID deviceId,
            UUID authenticatedUserId
    ) {

        if (deviceId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Device ID is required"
            );
        }

        return deviceRepository
                .findByIdAndUser_IdAndStatus(
                        deviceId,
                        authenticatedUserId,
                        DeviceStatus.ACTIVE
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Device is not active or does not belong to you"
                ));
    }

    // =====================================================
    // VERIFY DELIVERY OWNERSHIP
    // =====================================================

    private void validateDeliveryOwnership(
            MessageDelivery delivery,
            Device device
    ) {

        if (!delivery.getRecipientDevice().getId()
                .equals(device.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "This delivery does not belong to your device"
            );
        }

        if (delivery.getDeliveryPurpose() != DeliveryPurpose.RECIPIENT) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Sender synchronization deliveries cannot be acknowledged"
            );
        }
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
