package dev.commercepath.java.jvm;

import java.util.Map;
import java.util.function.ToLongFunction;
import jdk.jfr.Category;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;

/** Price lookups that leave a JDK Flight Recorder event behind, so slow ones can be found later. */
public final class PriceLookups {

    // region event
    /**
     * A custom JFR event. When no recording has enabled it, shouldCommit() is false and nothing is
     * written. When one has, each committed event stores its start time, duration, thread and the
     * fields below.
     */
    @Name("commerce.PriceLookup")
    @Label("Price lookup")
    @Category("Commerce")
    static final class PriceLookupEvent extends Event {
        @Label("SKU")
        String sku;

        @Label("Found")
        boolean found;
    }
    // endregion event

    private final ToLongFunction<String> source;

    public PriceLookups(ToLongFunction<String> source) {
        this.source = source;
    }

    // region lookup
    /** Returns the price in paise, or -1 when the SKU is unknown. */
    public long pricePaise(String sku) {
        PriceLookupEvent event = new PriceLookupEvent();
        event.begin();
        long price = source.applyAsLong(sku);
        event.end();
        if (event.shouldCommit()) {   // false unless a recording wants it, and it passed the threshold
            event.sku = sku;
            event.found = price >= 0;
            event.commit();
        }
        return price;
    }
    // endregion lookup

    /** A tiny in-memory source, for the examples. */
    public static ToLongFunction<String> fromMap(Map<String, Long> prices) {
        return sku -> prices.getOrDefault(sku, -1L);
    }
}
