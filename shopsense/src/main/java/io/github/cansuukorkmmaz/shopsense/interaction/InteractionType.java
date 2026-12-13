package io.github.cansuukorkmmaz.shopsense.interaction;

/**
 * Behavioural signals and how strongly each one expresses interest. The weight is what the
 * recommendation engine receives as implicit feedback.
 */
public enum InteractionType {
    VIEW(1.0),
    ADD_TO_CART(3.0),
    PURCHASE(5.0);

    private final double weight;

    InteractionType(double weight) {
        this.weight = weight;
    }

    public double weight() {
        return weight;
    }
}
