package dev.commercepath.spring.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

// region recorder
/**
 * A transaction manager with no database: it writes down when a transaction begins and ends, so a
 * test can see exactly which calls the @Transactional proxy wrapped. A call made while a transaction
 * is already open joins it, and records nothing.
 */
final class RecordingTransactionManager implements PlatformTransactionManager {

    private final List<String> events = new CopyOnWriteArrayList<>();
    private final ThreadLocal<Integer> depth = ThreadLocal.withInitial(() -> 0);

    @Override
    public TransactionStatus getTransaction(TransactionDefinition definition) {
        boolean outermost = depth.get() == 0;
        depth.set(depth.get() + 1);
        if (outermost) {
            String name = definition.getName();
            events.add("begin " + (name == null ? "?" : name.substring(name.lastIndexOf('.') + 1)));
        }
        return new SimpleTransactionStatus(outermost);
    }

    @Override
    public void commit(TransactionStatus status) {
        finish(status, "commit");
    }

    @Override
    public void rollback(TransactionStatus status) {
        finish(status, "rollback");
    }

    private void finish(TransactionStatus status, String outcome) {
        depth.set(depth.get() - 1);
        if (status.isNewTransaction()) {
            events.add(outcome);
        }
    }

    List<String> events() {
        return List.copyOf(events);
    }
}
// endregion recorder
