package com.lyrashop.order.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.lyrashop.config.OrderNotificationProperties;
import com.lyrashop.messaging.service.EmailOutboxService;
import com.lyrashop.order.entity.ShopOrder;
import com.lyrashop.order.entity.TrackingEvent;
import com.lyrashop.order.repository.TrackingEventRepository;
import com.lyrashop.user.repository.UserRepository;
import com.lyrashop.user.service.UserNotFoundException;

@Service
public class OrderActivityService {
    private final TrackingEventRepository tracking;
    private final UserRepository users;
    private final EmailOutboxService emails;
    private final OrderNotificationProperties properties;

    public OrderActivityService(TrackingEventRepository tracking, UserRepository users,
            EmailOutboxService emails, OrderNotificationProperties properties) {
        this.tracking = tracking;
        this.users = users;
        this.emails = emails;
        this.properties = properties;
    }

    // Persist the business event and its email together; never send SMTP in the order transaction.
    @Transactional(propagation = Propagation.MANDATORY)
    public TrackingEvent record(ShopOrder order, String status, String description, String location) {
        TrackingEvent event = tracking.save(new TrackingEvent(order.getId(), status, description, location, Instant.now()));
        if (properties.enabled() && OrderEmailTemplate.supports(status)) {
            var user = users.findById(order.getUserId()).orElseThrow(UserNotFoundException::new);
            var message = OrderEmailTemplate.render(order, user.getFullName(), status, description, properties.frontendUrl());
            emails.enqueueOnce("order:" + order.getId() + ":event:" + event.getId(), properties.fromAddress(),
                    user.getEmail(), message.subject(), message.body());
        }
        return event;
    }
}
