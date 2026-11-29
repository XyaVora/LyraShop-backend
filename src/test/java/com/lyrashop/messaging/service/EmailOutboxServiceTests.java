package com.lyrashop.messaging.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import com.lyrashop.messaging.entity.EmailOutbox;
import com.lyrashop.messaging.repository.EmailOutboxRepository;

class EmailOutboxServiceTests {
    private final EmailOutboxRepository outbox = mock(EmailOutboxRepository.class);
    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final EmailOutboxService service = new EmailOutboxService(outbox, sender, mock(JdbcTemplate.class));

    @Test
    void anImmediateRetryFromAnotherWorkerDoesNotIgnoreTheScheduledBackoff() {
        var email = EmailOutbox.create("shop@example.test", "buyer@example.test", "Order update", "Details");
        when(outbox.findPendingForUpdate(1L)).thenReturn(Optional.of(email));
        doThrow(new MailSendException("SMTP temporarily unavailable")).when(sender).send(any(SimpleMailMessage.class));
        service.deliver(1L);
        service.deliver(1L);
        verify(sender, times(1)).send(any(SimpleMailMessage.class));
        assertThat(email.getStatus()).isEqualTo("PENDING");
        assertThat(email.getAttempts()).isEqualTo(1);
        assertThat(email.getNextAttemptAt()).isAfter(Instant.now().plusSeconds(110));
    }

    @Test
    void repeatedDeliveryAfterSuccessfulSendDoesNotSendAgain() {
        var email = EmailOutbox.create("shop@example.test", "buyer@example.test", "Order update", "Details");
        when(outbox.findPendingForUpdate(1L)).thenAnswer(ignored -> "PENDING".equals(email.getStatus())
                ? Optional.of(email) : Optional.empty());
        service.deliver(1L);
        service.deliver(1L);
        verify(sender, times(1)).send(any(SimpleMailMessage.class));
        assertThat(email.getStatus()).isEqualTo("SENT");
        assertThat(email.getSentAt()).isNotNull();
    }

    @Test
    void smtpFailureStopsAfterFiveFailedAttempts() {
        var email = EmailOutbox.create("shop@example.test", "buyer@example.test", "Order update", "Details");
        when(outbox.findPendingForUpdate(1L)).thenAnswer(ignored -> "PENDING".equals(email.getStatus())
                ? Optional.of(email) : Optional.empty());
        doThrow(new MailSendException("SMTP unavailable")).when(sender).send(any(SimpleMailMessage.class));
        for (int attempt = 0; attempt < 6; attempt++) {
            ReflectionTestUtils.setField(email, "nextAttemptAt", Instant.now().minusSeconds(1));
            service.deliver(1L);
        }
        verify(sender, times(5)).send(any(SimpleMailMessage.class));
        assertThat(email.getStatus()).isEqualTo("FAILED");
        assertThat(email.getAttempts()).isEqualTo(5);
    }

    @Test
    void missingOrAlreadyProcessedEmailsDoNotCallSmtp() {
        when(outbox.findPendingForUpdate(1L)).thenReturn(Optional.empty());
        service.deliver(1L);
        verify(sender, never()).send(any(SimpleMailMessage.class));
    }
}
