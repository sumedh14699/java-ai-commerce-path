package dev.commercepath.capstone.deploy;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SmokeCheckTest {

    static HttpClient http;

    @BeforeAll
    static void client() {
        http = HttpClient.newHttpClient();
    }

    @AfterAll
    static void close() {
        http.close();
    }

    static List<String> check(ShopStub shop, Duration deadline)
            throws InterruptedException {
        return new SmokeCheck(http, Duration.ofMillis(50))
                .run(shop.url(), "RUN-9", "9", deadline);
    }

    // region pass-test
    @Test
    void aHealthyRevisionPassesAfterAColdStart() throws Exception {
        try (ShopStub shop = new ShopStub()) {
            shop.notReadyFor = 3;   // still starting for the first 3 calls

            assertThat(check(shop, Duration.ofSeconds(10))).isEmpty();
            assertThat(shop.startupCalls).hasValue(4);
            // The confirm call sent no token, for a checkout that cannot exist.
            assertThat(shop.confirmAuthorization).containsExactly("none");
            assertThat(shop.requests).noneMatch(r -> r.contains("/carts"));
        }
    }
    // endregion pass-test

    // region strict-test
    @Test
    void anythingButA401FromConfirmFailsTheCheck() throws Exception {
        for (int status : new int[] {200, 403, 404, 500}) {
            try (ShopStub shop = new ShopStub()) {
                shop.confirmStatus = status;
                assertThat(check(shop, Duration.ofSeconds(10)))
                        .singleElement().asString()
                        .startsWith("confirm without a token: expected 401, got "
                                + status);
            }
        }
    }

    @Test
    void aStockReplyWithoutAUsableLevelFailsTheCheck() throws Exception {
        for (String body : List.of("{\"units\":3}", "{\"available\":-1}",
                "{\"available\":\"3\"}", "<html>Not found</html>")) {
            try (ShopStub shop = new ShopStub()) {
                shop.stockBody = body;
                assertThat(check(shop, Duration.ofSeconds(10)))
                        .containsExactly("stock: no whole number 'available'"
                                + " >= 0 in the reply");
            }
        }
    }
    // endregion strict-test

    /**
     * Replies take 800 ms, so the third request starts with about 300 ms left
     * and the deadline cuts it short. The message still gives the last reply.
     */
    @Test
    void aRequestTheDeadlineCutsShortDoesNotHideTheLastReply() throws Exception {
        try (ShopStub shop = new ShopStub()) {
            shop.notReadyFor = -1;
            shop.startupDelay = Duration.ofMillis(800);

            List<String> failures = check(shop, Duration.ofSeconds(2));

            assertThat(failures).containsExactly("not ready within PT2S, last: 503");
            assertThat(shop.startupCalls.get()).isGreaterThanOrEqualTo(3);
        }
    }

    // region deadline-test
    @Test
    void aRevisionThatNeverGetsReadyFailsAtTheDeadline() throws Exception {
        try (ShopStub shop = new ShopStub()) {
            shop.notReadyFor = -1;
            long start = System.nanoTime();

            List<String> failures = check(shop, Duration.ofSeconds(1));

            assertThat(Duration.ofNanos(System.nanoTime() - start))
                    .isLessThan(Duration.ofSeconds(3));
            assertThat(failures).containsExactly(
                    "not ready within PT1S, last: 503");
            // It stops there: no stock read, no confirm attempt.
            assertThat(shop.requests).allMatch(r -> r.equals("GET /startup"));
        }
    }

    @Test
    void aSlowReplyCannotPushTheCheckPastItsDeadline() throws Exception {
        try (ShopStub shop = new ShopStub()) {
            shop.stockDelay = Duration.ofSeconds(5);
            long start = System.nanoTime();

            List<String> failures = check(shop, Duration.ofSeconds(1));

            assertThat(Duration.ofNanos(System.nanoTime() - start))
                    .isLessThan(Duration.ofSeconds(3));
            assertThat(failures).containsExactly(
                    "stock: expected 200, got no reply in time",
                    "confirm without a token: expected 401, got no reply in time");
        }
    }
    // endregion deadline-test

    @Test
    void aStockErrorIsReportedWithItsStatus() throws Exception {
        try (ShopStub shop = new ShopStub()) {
            shop.stockStatus = 500;
            assertThat(check(shop, Duration.ofSeconds(10)))
                    .containsExactly("stock: expected 200, got 500");
        }
    }
}
