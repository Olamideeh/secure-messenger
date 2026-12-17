
package com.secure.messenger.config;

import com.secure.messenger.websocket.DeviceHandshakeInterceptor;
import com.secure.messenger.websocket.MessengerWebSocketHandler;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final MessengerWebSocketHandler messengerWebSocketHandler;
    private final DeviceHandshakeInterceptor deviceHandshakeInterceptor;

    public WebSocketConfig(
            MessengerWebSocketHandler messengerWebSocketHandler,
            DeviceHandshakeInterceptor deviceHandshakeInterceptor
    ) {
        this.messengerWebSocketHandler = messengerWebSocketHandler;
        this.deviceHandshakeInterceptor = deviceHandshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(
            WebSocketHandlerRegistry registry
    ) {
        registry.addHandler(
                messengerWebSocketHandler,
                "/ws/messages"
        ).addInterceptors(deviceHandshakeInterceptor);
    }
}
