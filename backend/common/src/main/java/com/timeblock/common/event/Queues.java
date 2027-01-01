package com.timeblock.common.event;

import java.util.ArrayList;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;

public final class Queues {
    private Queues() {}

    /** A durable queue bound to the given event types, with its own dead-letter queue. */
    public static Declarables consumer(String name, String... types) {
        var exchange = new TopicExchange(DomainEvent.EXCHANGE, true, false);
        var dlx = new DirectExchange(DomainEvent.DEAD_LETTER_EXCHANGE, true, false);
        Queue queue = QueueBuilder.durable(name)
                .deadLetterExchange(DomainEvent.DEAD_LETTER_EXCHANGE).deadLetterRoutingKey(name).build();
        Queue dead = QueueBuilder.durable(name + ".dlq").build();
        var all = new ArrayList<Declarable>();
        all.add(exchange);
        all.add(dlx);
        all.add(queue);
        all.add(dead);
        all.add(BindingBuilder.bind(dead).to(dlx).with(name));
        for (String type : types) {
            Binding b = BindingBuilder.bind(queue).to(exchange).with(type);
            all.add(b);
        }
        return new Declarables(all);
    }
}
