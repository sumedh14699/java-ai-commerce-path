package dev.commercepath.cloud.gcp;

/** The search index's copy of stock levels, which product search filters by. */
public interface StockIndex {

    /**
     * Stores the level if the event is newer than the one stored for that SKU.
     *
     * @return false for an event that is older than, or the same as, the stored one
     * @throws Unavailable when the index cannot be reached; the same event may succeed later
     */
    boolean apply(StockChanged change);

    /** The index is down or overloaded. Not the event's fault. */
    final class Unavailable extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public Unavailable(String message) {
            super(message);
        }
    }
}
