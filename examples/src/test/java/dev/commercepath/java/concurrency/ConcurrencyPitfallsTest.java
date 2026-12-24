package dev.commercepath.java.concurrency;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Test;

/**
 * Each test pins down one failure the java-concurrency lesson describes. Latches and
 * barriers force the bad interleaving every time, so no test depends on luck or on sleeps.
 */
class ConcurrencyPitfallsTest {

    // region race
    /** The broken version: check, then act, with a gap that a second thread can fall into. */
    static final class CheckThenAct {
        private int available;
        private final Runnable gap;

        CheckThenAct(int available, Runnable gap) {
            this.available = available;
            this.gap = gap;
        }

        boolean reserve(int quantity) {
            if (available >= quantity) {
                gap.run();   // in production: a GC pause, a log call, the scheduler
                available -= quantity;
                return true;
            }
            return false;
        }
    }

    @Test
    void checkThenActSellsTheLastUnitTwice() throws Exception {
        CyclicBarrier bothChecked = new CyclicBarrier(2);
        CheckThenAct shoes = new CheckThenAct(1, () -> await(bothChecked));
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = executor.submit(() -> shoes.reserve(1));
            Future<Boolean> second = executor.submit(() -> shoes.reserve(1));
            assertThat(first.get()).isTrue();
            assertThat(second.get()).isTrue();   // two customers, one pair of shoes
        }

        Stock safe = new Stock(Map.of("RUN-9", 1));   // compareAndSet closes the gap
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = executor.submit(() -> safe.reserve("RUN-9", 1));
            Future<Boolean> second = executor.submit(() -> safe.reserve("RUN-9", 1));
            assertThat(first.get() ^ second.get()).isTrue();   // exactly one succeeds
        }
    }
    // endregion race

    // region deadlock
    @Test
    void twoLocksTakenInOppositeOrdersDeadlock() throws Exception {
        ReentrantLock shoes = new ReentrantLock();
        ReentrantLock socks = new ReentrantLock();
        CountDownLatch eachHoldsOne = new CountDownLatch(2);
        CountDownLatch bothTried = new CountDownLatch(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> cartA = executor.submit(lockBoth(shoes, socks, eachHoldsOne, bothTried));
            Future<Boolean> cartB = executor.submit(lockBoth(socks, shoes, eachHoldsOne, bothTried));
            assertThat(cartA.get()).isFalse();   // with lock() instead of tryLock(), both would wait for ever
            assertThat(cartB.get()).isFalse();
        }
    }

    static Callable<Boolean> lockBoth(ReentrantLock first, ReentrantLock second,
            CountDownLatch eachHoldsOne, CountDownLatch bothTried) {
        return () -> {
            first.lock();
            try {
                eachHoldsOne.countDown();
                eachHoldsOne.await();   // now each thread holds one lock and wants the other
                boolean got = second.tryLock(100, MILLISECONDS);
                bothTried.countDown();
                bothTried.await();      // keep the first lock until both have tried
                if (got) {
                    second.unlock();
                }
                return got;
            } finally {
                first.unlock();
            }
        };
    }
    // endregion deadlock

    // region bounded-queue
    @Test
    void aBoundedQueueRejectsWorkInsteadOfGrowingWithoutLimit() {
        CountDownLatch release = new CountDownLatch(1);
        ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 1, 0, SECONDS, new ArrayBlockingQueue<>(1));
        try {
            pool.execute(() -> await(release));   // takes the only thread
            pool.execute(() -> {});                // waits in the queue, which is now full
            assertThatThrownBy(() -> pool.execute(() -> {})).isInstanceOf(RejectedExecutionException.class);
        } finally {
            release.countDown();
            pool.shutdown();
        }

        ThreadPoolExecutor fixed = (ThreadPoolExecutor) Executors.newFixedThreadPool(1);
        assertThat(fixed.getQueue().remainingCapacity()).isEqualTo(Integer.MAX_VALUE);   // no limit at all
        fixed.shutdown();
    }
    // endregion bounded-queue

    // region wrapped-exceptions
    @Test
    void joinAndGetWrapTheRealException() {
        CompletableFuture<Long> price = CompletableFuture.supplyAsync(() -> {
            throw new IllegalStateException("pricing is down");
        });
        assertThatThrownBy(price::join)
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
        assertThatThrownBy(price::get)
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
        assertThat(price.exceptionally(error -> 0L).join()).isZero();   // a fallback ends the failure
    }
    // endregion wrapped-exceptions

    // region timeouts
    @Test
    void aFutureThatNeverCompletesNeedsATimeout() {
        CompletableFuture<String> stuck = new CompletableFuture<>();   // nothing will ever complete it
        assertThatThrownBy(() -> stuck.orTimeout(20, MILLISECONDS).join())
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(TimeoutException.class);

        CompletableFuture<String> alsoStuck = new CompletableFuture<>();
        assertThat(alsoStuck.completeOnTimeout("no reviews yet", 20, MILLISECONDS).join()).isEqualTo("no reviews yet");
    }
    // endregion timeouts

    // region lost-failure
    @Test
    void aSubmittedTaskKeepsItsFailureUntilSomeoneAsks() throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> sync = executor.submit(() -> {
                throw new IllegalStateException("search index sync failed");
            });
            // The task has failed, or soon will, but nothing is printed and nothing is thrown here.
            assertThatThrownBy(sync::get)
                    .isInstanceOf(ExecutionException.class)
                    .hasRootCauseMessage("search index sync failed");   // only get() shows it
        }
    }
    // endregion lost-failure

    static void await(CyclicBarrier barrier) {
        try {
            barrier.await(5, SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
