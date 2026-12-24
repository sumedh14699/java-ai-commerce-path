package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.evals.Judge.Verdict;
import dev.commercepath.ai.springai.ScriptedChatModel;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

class JudgeTest {

    static final String EXTRACTS = "[returns-1] Unworn shoes can be returned within 30 days of delivery.";
    static final String QUESTION = "Can I return shoes I have not worn?";

    // region judge-test
    @Test
    void theVerdictComesBackWithItsReason() {
        ScriptedChatModel model = new ScriptedChatModel().answers("""
                {"supported": false, "reason": "The extracts say nothing about free return pickup."}""");

        Verdict verdict = new Judge(ChatClient.create(model)).judge(EXTRACTS, QUESTION,
                "Yes, within 30 days [returns-1], and pickup is free.");

        assertThat(verdict).isEqualTo(new Verdict(false, "The extracts say nothing about free return pickup."));
        assertThat(model.lastSystemText()).isEqualTo(Judge.RUBRIC);
        assertThat(model.lastUserText()).contains(EXTRACTS, QUESTION, "pickup is free", "JSON");
    }

    @Test
    void anAnswerTheJudgeCannotParseIsAnErrorNotANo() {
        ScriptedChatModel model = new ScriptedChatModel().answers("Yes.");

        assertThatThrownBy(() -> new Judge(ChatClient.create(model)).judge(EXTRACTS, QUESTION, "Yes [returns-1]."))
                .isInstanceOf(RuntimeException.class);
    }
    // endregion judge-test

    @Test
    void bracesInAnAnswerStayText() {
        ScriptedChatModel model = new ScriptedChatModel().answers("{\"supported\": true, \"reason\": \"ok\"}");

        new Judge(ChatClient.create(model)).judge(EXTRACTS, QUESTION, "Use the code {SHOES10} [returns-1].");

        assertThat(model.lastUserText()).contains("{SHOES10}");
    }
}
