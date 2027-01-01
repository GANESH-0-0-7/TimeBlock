package com.timeblock.git.event;

import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.Queues;
import com.timeblock.git.service.RepositoryStorage;
import java.io.IOException;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Retries storage removal. Deleting is naturally idempotent, so no inbox is needed. */
@Configuration(proxyBeanMethods = false)
public class RepositoryDeletedListener {
    private final RepositoryStorage storage;

    public RepositoryDeletedListener(RepositoryStorage storage) { this.storage = storage; }

    @Bean
    static Declarables gitQueue() { return Queues.consumer("timeblock.git", "RepositoryDeleted"); }

    @RabbitListener(queues = "timeblock.git")
    public void on(DomainEvent event) throws IOException {
        storage.delete(event.text("storageKey"));
    }
}
