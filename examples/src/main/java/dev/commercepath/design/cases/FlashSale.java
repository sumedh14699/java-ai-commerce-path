package dev.commercepath.design.cases;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** 20 units, 200,000 buyers at 10:00. The gate turns most away; PostgreSQL decides for the rest. */
public final class FlashSale {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE sale_stock (sku text PRIMARY KEY, available int NOT NULL CHECK (available >= 0));
            CREATE TABLE sale_orders (
                sku         text NOT NULL,
                customer_id text NOT NULL,
                PRIMARY KEY (sku, customer_id)          -- one unit per customer, however often they press Buy
            );
            """;
    // endregion schema

    public enum Result { BOUGHT, SOLD_OUT, ALREADY_BOUGHT }

    /** How many buyers reached PostgreSQL: the load the gate let through. */
    final AtomicInteger databaseVisits = new AtomicInteger();

    private final StockGate gate;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public FlashSale(StockGate gate, JdbcTemplate jdbc, TransactionTemplate tx) {
        this.gate = gate;
        this.jdbc = jdbc;
        this.tx = tx;
    }

    // region buy
    public Result buy(String sku, String customerId) {
        StockGate.Pass pass = gate.tryEnter(sku, customerId);
        if (pass == StockGate.Pass.SOLD_OUT) {
            return Result.SOLD_OUT;                                   // most buyers stop here
        }
        boolean tookUnit = pass == StockGate.Pass.IN;                 // AGAIN: a retry, which takes no second unit
        Result result;
        try {
            result = Objects.requireNonNull(tx.execute(status -> {
                databaseVisits.incrementAndGet();
                int ordered = jdbc.update(
                        "INSERT INTO sale_orders (sku, customer_id) VALUES (?, ?) ON CONFLICT DO NOTHING", sku, customerId);
                if (ordered == 0) {
                    return Result.ALREADY_BOUGHT;                     // a retry, or a second browser tab
                }
                int taken = jdbc.update(
                        "UPDATE sale_stock SET available = available - 1 WHERE sku = ? AND available >= 1", sku);
                if (taken == 0) {
                    status.setRollbackOnly();                         // the gate let too many through; the database says no
                    return Result.SOLD_OUT;
                }
                return Result.BOUGHT;
            }));
        } catch (RuntimeException failure) {
            if (tookUnit) {
                gate.giveBack(sku, customerId);                       // nothing was sold, so the unit goes back
            }
            throw failure;
        }
        if (tookUnit && result == Result.ALREADY_BOUGHT) {
            gate.giveBack(sku, customerId);
        }
        return result;
    }
    // endregion buy
}
