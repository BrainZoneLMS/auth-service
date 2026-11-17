package com.lms.auth.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.auth.entity.OutboxEvent;
import com.lms.auth.entity.OutboxEvent.OutboxStatus;
import com.lms.auth.repository.OutboxEventRepository;
import com.lms.common.event.DomainEventEnvelope;
import com.lms.common.event.EventConstants;
import com.lms.common.event.EventType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Worker quét và xuất bản các sự kiện trong bảng outbox_events sang RabbitMQ Topic Exchange (lms.events).
 * Triển khai theo Transactional Outbox Pattern (ADR-002, DES-SRV-01 §3.2.8 & §6.1).
 * Quét theo chỉ mục idx_outbox_pending với trạng thái PENDING và FAILED.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxEventPublisher {

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    @Value("${lms.rabbitmq.exchange:lms.events}")
    private String exchangeName;

    @Value("${lms.outbox.batch-size:50}")
    private int batchSize;

    @Value("${lms.outbox.max-retries:3}")
    private int maxRetries;

    /**
     * Định kỳ quét các outbox event chưa được gửi (PENDING hoặc FAILED với retry_count < maxRetries).
     * Mặc định quét mỗi 10 giây (10000ms), hoãn lần quét đầu tiên 10 giây sau khi ứng dụng khởi động.
     */
    @Scheduled(
            fixedDelayString = "${lms.outbox.poll-interval-ms:10000}",
            initialDelayString = "${lms.outbox.initial-delay-ms:10000}"
    )
    public void publishPendingEvents() {
        Pageable pageable = PageRequest.of(0, batchSize);
        List<OutboxEvent> pendingEvents = outboxEventRepository.findPendingEvents(
                List.of(OutboxStatus.PENDING, OutboxStatus.FAILED),
                maxRetries,
                pageable
        );

        if (pendingEvents.isEmpty()) {
            return;
        }

        log.debug("Found {} pending outbox events to publish", pendingEvents.size());

        for (OutboxEvent event : pendingEvents) {
            publishSingleEvent(event);
        }
    }

    /**
     * Xuất bản một sự kiện đơn lẻ sang RabbitMQ trong một giao dịch con độc lập (REQUIRES_NEW).
     * Tránh việc một sự kiện lỗi làm ảnh hưởng đến các sự kiện khác trong cùng batch.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void publishSingleEvent(OutboxEvent event) {
        try {
            String routingKey = resolveRoutingKey(event.getEventType());

            MessageProperties properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setContentEncoding(StandardCharsets.UTF_8.name());
            properties.setMessageId(event.getOutboxEventId().toString());
            if (event.getCreatedAt() != null) {
                properties.setTimestamp(Date.from(event.getCreatedAt()));
            }
            properties.setHeader("aggregateType", event.getAggregateType());
            if (event.getAggregateId() != null) {
                properties.setHeader("aggregateId", event.getAggregateId().toString());
            }
            properties.setHeader("eventType", event.getEventType());

            Message message = new Message(event.getPayload().getBytes(StandardCharsets.UTF_8), properties);
            rabbitTemplate.send(exchangeName, routingKey, message);

            event.markSent();
            outboxEventRepository.save(event);

            log.info("Successfully published outbox event [id={}, type={}, routingKey={}] to exchange [{}]",
                    event.getOutboxEventId(), event.getEventType(), routingKey, exchangeName);
        } catch (Exception ex) {
            String errorMessage = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            event.markFailed(errorMessage);
            outboxEventRepository.save(event);

            log.error("Failed to publish outbox event [id={}, type={}, retry={}/{}]: {}",
                    event.getOutboxEventId(), event.getEventType(), event.getRetryCount(), maxRetries, errorMessage);
        }
    }

    /**
     * Xác định Routing Key chuẩn hóa dựa trên EventType.
     * Tương thích với hằng số EventConstants trong lms-common và quy chuẩn ADR-001.
     */
    public String resolveRoutingKey(String eventType) {
        if (eventType == null || eventType.isBlank()) {
            return "auth.unknown";
        }

        try {
            EventType typeEnum = EventType.valueOf(eventType.trim());
            return typeEnum.getDefaultRoutingKey();
        } catch (IllegalArgumentException ignored) {
            // Fallback nếu eventType là chuỗi tự do
            return switch (eventType.trim().toUpperCase()) {
                case "USER_REGISTERED" -> EventConstants.RK_AUTH_USER_REGISTERED;
                case "PASSWORD_RESET_REQUESTED" -> EventConstants.RK_AUTH_PASSWORD_RESET;
                case "OTP_SENT", "AUTH_OTP_SENT" -> EventConstants.RK_AUTH_OTP_SENT;
                case "OTP_REQUESTED", "AUTH_OTP_REQUESTED" -> EventConstants.RK_AUTH_OTP_REQUESTED;
                case "OTP_GENERATED", "AUTH_OTP_GENERATED" -> EventConstants.RK_AUTH_OTP_GENERATED;
                default -> "auth." + eventType.trim().toLowerCase().replace('_', '.');
            };
        }
    }

    /**
     * Phương thức tiện ích hỗ trợ các service ghi nhận sự kiện vào hàng đợi Outbox.
     *
     * @param aggregateType Loại aggregate (vd: "User")
     * @param aggregateId   ID của aggregate
     * @param eventType     Mã loại sự kiện (vd: "USER_REGISTERED")
     * @param envelope      Phong bì thông điệp chuẩn DomainEventEnvelope
     * @return Bản ghi OutboxEvent đã được lưu ở trạng thái PENDING
     */
    @Transactional
    public OutboxEvent enqueueEvent(String aggregateType, UUID aggregateId, String eventType, DomainEventEnvelope<?> envelope) {
        try {
            String payloadJson = objectMapper.writeValueAsString(envelope);
            OutboxEvent event = OutboxEvent.builder()
                    .aggregateType(aggregateType)
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .payload(payloadJson)
                    .status(OutboxStatus.PENDING)
                    .retryCount(0)
                    .createdAt(Instant.now())
                    .build();

            return outboxEventRepository.save(event);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize domain event envelope for outbox: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to serialize outbox event payload", e);
        }
    }

    /**
     * Phương thức tiện ích rút gọn: tự động gói payload vào DomainEventEnvelope và lưu vào outbox.
     */
    @Transactional
    public <T> OutboxEvent enqueue(String aggregateType, UUID aggregateId, EventType eventType, String correlationId, T payload) {
        DomainEventEnvelope<T> envelope = DomainEventEnvelope.of(
                eventType.name(),
                "auth-service",
                correlationId != null ? correlationId : UUID.randomUUID().toString(),
                aggregateId != null ? aggregateId.toString() : null,
                payload
        );
        return enqueueEvent(aggregateType, aggregateId, eventType.name(), envelope);
    }

    /**
     * Phương thức ghi nhận trực tiếp raw payload JSON vào hàng đợi Outbox.
     */
    @Transactional
    public OutboxEvent enqueueRaw(String aggregateType, UUID aggregateId, String eventType, String rawPayloadJson) {
        OutboxEvent event = OutboxEvent.builder()
                .aggregateType(aggregateType)
                .aggregateId(aggregateId)
                .eventType(eventType)
                .payload(rawPayloadJson != null ? rawPayloadJson : "{}")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .createdAt(Instant.now())
                .build();

        return outboxEventRepository.save(event);
    }
}
