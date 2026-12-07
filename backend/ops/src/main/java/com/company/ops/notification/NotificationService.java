package com.company.ops.notification;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final String webhookUrl; private final ObjectMapper objectMapper;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    public NotificationService(@Value("${app.notification.webhook-url:}")String webhookUrl,ObjectMapper objectMapper){this.webhookUrl=webhookUrl;this.objectMapper=objectMapper;}

    @Async
    public void send(String event,Long jobId,String status,String message){
        if(webhookUrl.isBlank())return;
        try{
            String body=objectMapper.writeValueAsString(Map.of("event",event,"jobId",jobId,"status",status,
                    "message",message,"timestamp",Instant.now().toString()));
            HttpRequest request=HttpRequest.newBuilder(URI.create(webhookUrl)).timeout(Duration.ofSeconds(5))
                    .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<Void> response=client.send(request,HttpResponse.BodyHandlers.discarding());
            if(response.statusCode()<200||response.statusCode()>=300)log.warn("notification webhook returned status {}",response.statusCode());
        }catch(Exception exception){log.warn("notification webhook failed: {}",exception.getMessage());}
    }

    @Async
    public void sendAlert(String event,Long alertId,String severity,String message){
        if(webhookUrl.isBlank())return;
        try{
            String body=objectMapper.writeValueAsString(Map.of("event",event,"alertId",alertId,"severity",severity,
                    "message",message,"timestamp",Instant.now().toString()));
            HttpRequest request=HttpRequest.newBuilder(URI.create(webhookUrl)).timeout(Duration.ofSeconds(5))
                    .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<Void> response=client.send(request,HttpResponse.BodyHandlers.discarding());
            if(response.statusCode()<200||response.statusCode()>=300)log.warn("alert webhook returned status {}",response.statusCode());
        }catch(Exception exception){log.warn("alert webhook failed: {}",exception.getMessage());}
    }
}
