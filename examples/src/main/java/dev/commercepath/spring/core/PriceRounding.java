package dev.commercepath.spring.core;

/** Rounds a price to a step, such as a whole rupee (100 paise), with halves rounded up. */
public record PriceRounding(long stepPaise) {

    public PriceRounding {
        if (stepPaise < 1) {
            throw new IllegalArgumentException("stepPaise must be at least 1");
        }
    }

    public long round(long pricePaise) {
        if (pricePaise < 0) {
            throw new IllegalArgumentException("price must not be negative");
        }
        long remainder = pricePaise % stepPaise;
        long down = pricePaise - remainder;
        return remainder * 2 >= stepPaise ? Math.addExact(down, stepPaise) : down;
    }
}
