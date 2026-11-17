package com.lms.auth.unit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.auth.entity.OutboxEvent;
import com.lms.auth.entity.OutboxEvent.OutboxStatus;
import com.lms.auth.repository.OutboxEventRepository;
import com.lms.auth.service.OutboxEventPublisher;
import com.lms.common.event.DomainEventEnvelope;
import com.lms.common.event.EventConstants;
import com.lms.common.event.EventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxEventPublisherTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    private ObjectMapper objectMapper;
    private OutboxEventPublisher publisher;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        publisher = new OutboxEventPublisher(outboxEventRepository, rabbitTemplate, objectMapper);
        ReflectionTestUtils.setField(publisher, "exchangeName", "lms.events");
        ReflectionTestUtils.setField(publisher, "batchSize", 50);
        ReflectionTestUtils.setField(publisher, "maxRetries", 3);
    }

    @Test
    @DisplayName("Quét và xuất bản event PENDING sang RabbitMQ thành công, cập nhật trạng thái SENT")
    void publishPendingEvents_Success() {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        OutboxEvent event = OutboxEvent.builder()
                .outboxEventId(eventId)
                .aggregateType("User")
                .aggregateId(userId)
                .eventType("USER_REGISTERED")
                .payload("{\"userId\":\"" + userId + "\",\"email\":\"test@lms.com\"}")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .createdAt(Instant.now())
                .build();

        when(outboxEventRepository.findPendingEvents(any(), eq(3), any())).thenReturn(List.of(event));

        publisher.publishPendingEvents();

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate, times(1)).send(eq("lms.events"), eq(EventConstants.RK_AUTH_USER_REGISTERED), messageCaptor.capture());

        Message publishedMessage = messageCaptor.getValue();
        assertEquals("application/json", publishedMessage.getMessageProperties().getContentType());
        assertEquals(eventId.toString(), publishedMessage.getMessageProperties().getMessageId());

        assertEquals(OutboxStatus.SENT, event.getStatus());
        assertNotNull(event.getProcessedAt());
        verify(outboxEventRepository, times(1)).save(event);
    }

    @Test
    @DisplayName("Khi RabbitMQ bị lỗi, đánh dấu FAILED, tăng retry_count và lưu last_error")
    void publishPendingEvents_BrokerFailure_MarksFailed() {
        UUID eventId = UUID.randomUUID();
        OutboxEvent event = OutboxEvent.builder()
                .outboxEventId(eventId)
                .aggregateType("User")
                .aggregateId(UUID.randomUUID())
                .eventType("PASSWORD_RESET_REQUESTED")
                .payload("{\"email\":\"forgot@lms.com\"}")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .createdAt(Instant.now())
                .build();

        when(outboxEventRepository.findPendingEvents(any(), eq(3), any())).thenReturn(List.of(event));
        doThrow(new AmqpException("RabbitMQ connection refused")).when(rabbitTemplate).send(any(), any(), any(Message.class));

        publisher.publishPendingEvents();

        assertEquals(OutboxStatus.FAILED, event.getStatus());
        assertEquals(1, event.getRetryCount());
        assertTrue(event.getLastError().contains("RabbitMQ connection refused"));
        verify(outboxEventRepository, times(1)).save(event);
    }

    @Test
    @DisplayName("Kiểm tra giải quyết routing key khớp với EventConstants và EventType chuẩn")
    void resolveRoutingKey_StandardConventions() {
        assertEquals(EventConstants.RK_AUTH_USER_REGISTERED, publisher.resolveRoutingKey("USER_REGISTERED"));
        assertEquals(EventConstants.RK_AUTH_PASSWORD_RESET, publisher.resolveRoutingKey("PASSWORD_RESET_REQUESTED"));
        assertEquals(EventConstants.RK_AUTH_OTP_SENT, publisher.resolveRoutingKey("OTP_SENT"));
        assertEquals(EventConstants.RK_AUTH_OTP_REQUESTED, publisher.resolveRoutingKey("OTP_REQUESTED"));
        assertEquals(EventConstants.RK_AUTH_OTP_GENERATED, publisher.resolveRoutingKey("OTP_GENERATED"));
        assertEquals("auth.unknown", publisher.resolveRoutingKey(null));
        assertEquals("auth.custom.action", publisher.resolveRoutingKey("CUSTOM_ACTION"));
    }

    @Test
    @DisplayName("enqueueEvent lưu đúng phong bì DomainEventEnvelope vào bảng outbox_events")
    void enqueueEvent_Success() {
        UUID userId = UUID.randomUUID();
        DomainEventEnvelope<Map<String, String>> envelope = DomainEventEnvelope.of(
                "USER_REGISTERED",
                "auth-service",
                Map.of("userId", userId.toString(), "email", "newuser@lms.com")
        );

        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OutboxEvent saved = publisher.enqueueEvent("User", userId, "USER_REGISTERED", envelope);

        assertNotNull(saved);
        assertEquals("User", saved.getAggregateType());
        assertEquals(userId, saved.getAggregateId());
        assertEquals("USER_REGISTERED", saved.getEventType());
        assertEquals(OutboxStatus.PENDING, saved.getStatus());
        assertEquals(0, saved.getRetryCount());
        assertTrue(saved.getPayload().contains("newuser@lms.com"));
        verify(outboxEventRepository, times(1)).save(any(OutboxEvent.class));
    }
}
