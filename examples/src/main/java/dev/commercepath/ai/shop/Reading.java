package dev.commercepath.ai.shop;

/** The result of reading a customer's request: filters the service can use, or a reason to ask again. */
// region reading
public sealed interface Reading {

    record Understood(ShoppingRequest request) implements Reading {
    }

    record NotUnderstood(String reason) implements Reading {
    }
}
// endregion reading
