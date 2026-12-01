
package com.secure.messenger.service;

import com.secure.messenger.entity.Device;
import com.secure.messenger.entity.User;
import com.secure.messenger.enums.DevicePlatform;
import com.secure.messenger.enums.DeviceStatus;
import com.secure.messenger.repository.DeviceRepository;
import com.secure.messenger.repository.UserRepository;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class DeviceService {

    private final DeviceRepository deviceRepository;
    private final UserRepository userRepository;

    public DeviceService(
            DeviceRepository deviceRepository,
            UserRepository userRepository
    ) {
        this.deviceRepository = deviceRepository;
        this.userRepository = userRepository;
    }

    private UUID getAuthenticatedUserId() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            throw new IllegalStateException("User is not authenticated");
        }

        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Authenticated user ID is invalid",
                    exception
            );
        }
    }

    private User getAuthenticatedUser() {

        UUID userId = getAuthenticatedUserId();

        return userRepository.findById(userId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Authenticated user not found"
                        )
                );
    }

    private void validateUserPhoneVerification(User user) {

        if (!user.isPhoneVerified()) {
            throw new IllegalStateException(
                    "Phone number must be verified before registering a device"
            );
        }
    }

    private boolean hasRegisteredDevices(UUID userId) {

        return !deviceRepository
                .findAllByUser_Id(userId)
                .isEmpty();
    }

    private DeviceStatus determineDeviceStatus(UUID userId) {

        if (hasRegisteredDevices(userId)) {
            return DeviceStatus.PENDING;
        }

        return DeviceStatus.ACTIVE;
    }

    @Transactional
    public Device registerDevice(
            String deviceName,
            DevicePlatform platform
    ) {

        // Validate request data
        if (deviceName == null || deviceName.isBlank()) {
            throw new IllegalArgumentException(
                    "Device name is required"
            );
        }

        if (deviceName.length() > 100) {
            throw new IllegalArgumentException(
                    "Device name cannot exceed 100 characters"
            );
        }

        if (platform == null) {
            throw new IllegalArgumentException(
                    "Device platform is required"
            );
        }

        // Identify authenticated user
        User user = getAuthenticatedUser();

        // Verify phone number
        validateUserPhoneVerification(user);

        UUID userId = user.getId();

        // Determine device status
        DeviceStatus status = determineDeviceStatus(userId);

        // Create device
        Device device = new Device(
                user,
                deviceName.trim(),
                platform
        );

        device.setStatus(status);

        // First device is automatically activated
        if (status == DeviceStatus.ACTIVE) {
            device.setApprovedAt(OffsetDateTime.now());
        }

        // Persist device
        return deviceRepository.save(device);
    }
}
