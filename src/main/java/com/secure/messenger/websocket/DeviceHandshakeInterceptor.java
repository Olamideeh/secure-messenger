
package com.secure.messenger.websocket;

import com.secure.messenger.entity.Device;
import com.secure.messenger.enums.DeviceStatus;
import com.secure.messenger.repository.DeviceRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.UUID;

@Component
public class DeviceHandshakeInterceptor implements HandshakeInterceptor {

    private final DeviceRepository deviceRepository;

    public DeviceHandshakeInterceptor(
            DeviceRepository deviceRepository
    ) {
        this.deviceRepository = deviceRepository;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {

        if (request.getPrincipal() == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        UUID userId;

        try {
            userId = UUID.fromString(
                    request.getPrincipal().getName()
            );
        } catch (IllegalArgumentException exception) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        String deviceIdValue =
                UriComponentsBuilder
                        .fromUri(request.getURI())
                        .build()
                        .getQueryParams()
                        .getFirst("deviceId");

        if (deviceIdValue == null || deviceIdValue.isBlank()) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }

        UUID deviceId;

        try {
            deviceId = UUID.fromString(deviceIdValue);
        } catch (IllegalArgumentException exception) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }

        Device device = deviceRepository
                .findByIdAndUser_IdAndStatus(
                        deviceId,
                        userId,
                        DeviceStatus.ACTIVE
                )
                .orElse(null);

        if (device == null) {
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }

        attributes.put("userId", userId);
        attributes.put("deviceId", deviceId);

        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
        // No additional action required.
    }
}
