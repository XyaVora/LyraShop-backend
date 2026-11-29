package com.lyrashop.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.lyrashop.config.OrderNotificationProperties;
import com.lyrashop.messaging.service.EmailOutboxService;
import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.ShopOrder;
import com.lyrashop.order.entity.TrackingEvent;
import com.lyrashop.order.repository.TrackingEventRepository;
import com.lyrashop.user.repository.UserRepository;

class OrderActivityServiceTests {
    @Test
    void disablingOrderEmailsStillRecordsTheCustomerVisibleHistory() {
        var tracking = mock(TrackingEventRepository.class);
        var users = mock(UserRepository.class);
        var emails = mock(EmailOutboxService.class);
        when(tracking.save(any())).thenAnswer(call -> {
            TrackingEvent event = call.getArgument(0);
            ReflectionTestUtils.setField(event, "id", 1L);
            return event;
        });
        var service = new OrderActivityService(tracking, users, emails,
                new OrderNotificationProperties(false, "https://shop.example.test", "no-reply@example.test"));
        var order = ShopOrder.create(UUID.randomUUID(), BigDecimal.TEN, PaymentMethod.COD, "Address", "0900000000", null);
        ReflectionTestUtils.setField(order, "id", UUID.randomUUID());
        var event = service.record(order, "ORDER_PLACED", "Đã tiếp nhận", null);
        assertThat(event.getStatus()).isEqualTo("ORDER_PLACED");
        verifyNoInteractions(users, emails);
    }
}
