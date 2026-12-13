package io.github.cansuukorkmmaz.shopsense.recommendation;

/**
 * Failures when calling the recommendation engine.
 *
 * <ul>
 *   <li>{@link Unavailable}: network errors, timeouts and 5xx answers. These count as failures
 *       for the circuit breaker and are retried once.</li>
 *   <li>{@link NotFound}: the engine does not know the item (e.g. a product added after the
 *       model was trained). The engine itself is healthy, so the circuit breaker ignores it.</li>
 * </ul>
 */
public abstract sealed class RecommenderClientException extends RuntimeException
        permits RecommenderClientException.Unavailable, RecommenderClientException.NotFound {

    protected RecommenderClientException(String message, Throwable cause) {
        super(message, cause);
    }

    public static final class Unavailable extends RecommenderClientException {
        public Unavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class NotFound extends RecommenderClientException {
        public NotFound(String message) {
            super(message, null);
        }
    }
}
