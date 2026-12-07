package com.company.ops.config;

import com.company.ops.asset.terminal.SshTerminalWebSocketHandler;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
    private final SshTerminalWebSocketHandler terminalHandler;
    private final String[] allowedOriginPatterns;

    public WebSocketConfig(
            SshTerminalWebSocketHandler terminalHandler,
            @Value("${app.web-ssh.allowed-origin-patterns:http://localhost:5173,http://127.0.0.1:5173}")
            String allowedOriginPatterns) {
        this.terminalHandler = terminalHandler;
        this.allowedOriginPatterns = Arrays.stream(allowedOriginPatterns.split(","))
                .map(String::trim).filter(value -> !value.isBlank()).toArray(String[]::new);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(terminalHandler, "/ws/ssh-terminal")
                .setAllowedOriginPatterns(allowedOriginPatterns);
    }
}
