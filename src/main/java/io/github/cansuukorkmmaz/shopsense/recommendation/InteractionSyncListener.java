package io.github.cansuukorkmmaz.shopsense.recommendation;

import io.github.cansuukorkmmaz.shopsense.config.AsyncConfig;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionRecordedEvent;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Forwards stored interactions to the engine as live feedback.
 *
 * <p>Runs after the business transaction commits (a rolled-back order never reaches the engine)
 * and on a separate thread pool, so checkout latency does not depend on the engine. A failed
 * delivery is only logged: the interaction is already persisted in PostgreSQL and the engine can
 * be retrained from there.
 */
@Component
public class InteractionSyncListener {

    private static final Logger log = LoggerFactory.getLogger(InteractionSyncListener.class);

    private final RecommenderClient client;
    private final RecommenderProperties properties;
    private final RecommendationCache cache;

    public InteractionSyncListener(RecommenderClient client, RecommenderProperties properties,
                                   RecommendationCache cache) {
        this.client = client;
        this.properties = properties;
        this.cache = cache;
    }

    @Async(AsyncConfig.RECOMMENDER_EXECUTOR)
    @TransactionalEventListener(fallbackExecution = true)
    public void onInteraction(InteractionRecordedEvent event) {
        try {
            client.sendInteraction(properties.engineUserId(event.userId()), event.sku(), event.type().weight(),
                    event.type().name().toLowerCase(Locale.ROOT));
        } catch (RecommenderClientException.NotFound e) {
            log.debug("Engine does not know item {} yet; interaction kept only in the database", event.sku());
        } catch (RuntimeException e) {
            log.warn("Could not forward {} of user {} to the recommender: {}", event.type(), event.userId(), e.toString());
        } finally {
            cache.evict(event.userId());
        }
    }
}
