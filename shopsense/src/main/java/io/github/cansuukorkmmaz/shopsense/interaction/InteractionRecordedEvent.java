package io.github.cansuukorkmmaz.shopsense.interaction;

/** Published after an interaction is stored; forwarded to the recommender once the transaction commits. */
public record InteractionRecordedEvent(Long userId, String sku, InteractionType type) {
}
