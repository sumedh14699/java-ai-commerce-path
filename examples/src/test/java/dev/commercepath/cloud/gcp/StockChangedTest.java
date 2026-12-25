package dev.commercepath.cloud.gcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class StockChangedTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void readsTheEventAndIgnoresFieldsItDoesNotKnow() {
        StockChanged change = JSON.readValue(
                "{\"sku\":\"TR-2\",\"available\":4,\"version\":3,\"warehouse\":\"BLR\"}",
                StockChanged.class);
        assertThat(change).isEqualTo(new StockChanged("TR-2", 4, 3));
    }

    @Test
    void anEventWithoutItsVersionIsRejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new StockChanged("TR-2", 4, 0))
                .withMessage("version is missing");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new StockChanged(" ", 4, 1))
                .withMessage("sku is missing");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new StockChanged("TR-2", -1, 1))
                .withMessage("available is negative");
    }
}
