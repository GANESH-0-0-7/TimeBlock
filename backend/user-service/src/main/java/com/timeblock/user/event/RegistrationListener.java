package com.timeblock.user.event;

import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.EventInbox;
import com.timeblock.common.event.Queues;
import com.timeblock.user.service.ProfileService;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.Transactional;

@Configuration(proxyBeanMethods = false)
public class RegistrationListener {
    private final EventInbox inbox;
    private final ProfileService profiles;

    public RegistrationListener(EventInbox inbox, ProfileService profiles) {
        this.inbox = inbox;
        this.profiles = profiles;
    }

    @Bean
    static Declarables userQueue() { return Queues.consumer("timeblock.user", "UserRegistered"); }

    @RabbitListener(queues = "timeblock.user")
    @Transactional
    public void on(DomainEvent event) {
        if (inbox.firstDelivery(event)) profiles.ensure(event.actorId(), event.text("username"));
    }
}
