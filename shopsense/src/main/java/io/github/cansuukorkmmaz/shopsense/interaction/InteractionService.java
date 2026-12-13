package io.github.cansuukorkmmaz.shopsense.interaction;

import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores behavioural events in PostgreSQL (the durable record, usable for offline retraining)
 * and publishes them so they reach the recommendation engine asynchronously.
 */
@Service
public class InteractionService {

    private final InteractionRepository interactionRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;

    public InteractionService(InteractionRepository interactionRepository, UserRepository userRepository,
                              ApplicationEventPublisher events) {
        this.interactionRepository = interactionRepository;
        this.userRepository = userRepository;
        this.events = events;
    }

    @Transactional
    public void record(Long userId, Product product, InteractionType type) {
        interactionRepository.save(new Interaction(userRepository.getReferenceById(userId), product, type));
        events.publishEvent(new InteractionRecordedEvent(userId, product.getSku(), type));
    }
}
