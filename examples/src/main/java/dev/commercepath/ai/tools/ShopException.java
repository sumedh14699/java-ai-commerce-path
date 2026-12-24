package dev.commercepath.ai.tools;

/** A refusal by the shop, with a message written to be shown to the customer, and so to the model. */
public class ShopException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ShopException(String message) {
        super(message);
    }
}
