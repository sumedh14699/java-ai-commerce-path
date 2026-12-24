package dev.commercepath.spring.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.transaction.annotation.Transactional;

/** Places orders inside a transaction. The transaction is added by a proxy, not by this class. */
public class OrderService {

    private final List<String> placed = new CopyOnWriteArrayList<>();

    // region transactional
    @Transactional
    public void place(String orderId) {
        placed.add(orderId);
    }

    /** One transaction around the whole batch: the proxy starts it before this method runs. */
    @Transactional
    public void placeBatch(List<String> orderIds) {
        for (String id : orderIds) {
            place(id);   // runs inside the batch's transaction
        }
    }
    // endregion transactional

    // region self-call
    /** Not transactional. Calling place on "this" skips the proxy, so no transaction starts at all. */
    public void placeEach(List<String> orderIds) {
        for (String id : orderIds) {
            place(id);
        }
    }
    // endregion self-call

    // region rollback
    /** Records the order, then fails, to show which exceptions roll the transaction back. */
    @Transactional
    public void placeThenFail(String orderId, Exception failure) throws Exception {
        placed.add(orderId);
        throw failure;
    }

    /** The same, but any exception rolls back, checked or not. */
    @Transactional(rollbackFor = Exception.class)
    public void placeThenFailSafely(String orderId, Exception failure) throws Exception {
        placed.add(orderId);
        throw failure;
    }
    // endregion rollback

    // region final
    /** final: a class-based proxy cannot override it, so it runs on the proxy object itself. */
    public final int placedCount() {
        return placed.size();
    }
    // endregion final

    public List<String> placed() {
        return List.copyOf(placed);
    }
}
