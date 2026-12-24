package dev.commercepath.ai.springai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.basics.DailySpendLimit;
import dev.commercepath.ai.basics.ModelPrice;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

class SpendGuardAdvisorTest {

    // region advisor-test
    @Test
    void refusesCallsOnceTheDaysLimitIsSpentWithoutReachingTheModel() {
        ScriptedChatModel model = new ScriptedChatModel()
                .answers("first answer", "end_turn", 2_000, 200)   // $0.008 + $0.004 on Claude Opus 5.6
                .answers("second answer", "end_turn", 2_000, 200);
        DailySpendLimit limit = new DailySpendLimit(new BigDecimal("0.01"), RequestReaderTest.NOON_IN_INDIA);
        ChatClient chat = ChatClient.builder(model)
                .defaultAdvisors(new SpendGuardAdvisor(limit, ModelPrice.OPUS_5_6))
                .build();

        assertThat(chat.prompt().user("one").call().content()).isEqualTo("first answer");
        assertThat(limit.spentToday()).isEqualByComparingTo("0.012");

        assertThatThrownBy(() -> chat.prompt().user("two").call().content())
                .isInstanceOf(DailySpendLimit.LimitReached.class);
        assertThat(model.prompts).hasSize(1);
    }
    // endregion advisor-test
}
