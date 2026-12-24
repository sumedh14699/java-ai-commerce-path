package dev.commercepath.ai.basics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.basics.ModelReply.StopReason;
import org.junit.jupiter.api.Test;

class ModelReplyTest {

    // region stop-test
    @Test
    void aFinishedAnswerIsReturned() {
        ModelReply reply = new ModelReply("Two pairs match.", StopReason.fromApi("end_turn"), CallUsage.of(900, 40));

        assertThat(reply.completeText()).isEqualTo("Two pairs match.");
    }

    @Test
    void anAnswerCutOffAtMaxTokensIsAnErrorNotAShortAnswer() {
        ModelReply cut = new ModelReply("{\"category\":\"running sh", StopReason.fromApi("max_tokens"),
                CallUsage.of(900, 4_096));

        assertThatThrownBy(cut::completeText).isInstanceOf(ModelReply.Truncated.class);
    }

    @Test
    void anAnswerCutOffByTheContextWindowIsAlsoIncomplete() {
        ModelReply cut = new ModelReply("The first three", StopReason.fromApi("model_context_window_exceeded"),
                CallUsage.of(999_000, 1_000));

        assertThatThrownBy(cut::completeText).isInstanceOf(ModelReply.Truncated.class);
    }

    @Test
    void aRefusalArrivesAsANormalResponse() {
        ModelReply refused = new ModelReply("", StopReason.fromApi("refusal"), CallUsage.of(900, 3));

        assertThatThrownBy(refused::completeText).isInstanceOf(ModelReply.Refused.class);
    }
    // endregion stop-test
}
