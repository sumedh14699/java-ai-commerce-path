package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.evals.JudgeAgreement.Agreement;
import dev.commercepath.ai.evals.JudgeAgreement.Labelled;
import dev.commercepath.ai.springai.ScriptedChatModel;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

class JudgeAgreementTest {

    static final String EXTRACTS = "[returns-1] Unworn shoes can be returned within 30 days of delivery.";
    static final String QUESTION = "Can I return shoes I have not worn?";

    /** Answers that a person has graded, each kind of mistake included. */
    static final List<Labelled> LABELLED = List.of(
            new Labelled(EXTRACTS, QUESTION, "Yes, within 30 days of delivery [returns-1].", true),
            new Labelled(EXTRACTS, QUESTION, "Yes, within 60 days [returns-1].", false),
            new Labelled(EXTRACTS, QUESTION, "Yes [returns-1], and pickup is free.", false),
            new Labelled(EXTRACTS, QUESTION, "Unworn pairs can go back within 30 days [returns-1].", true));

    static String verdict(boolean supported) {
        return "{\"supported\": " + supported + ", \"reason\": \"scripted\"}";
    }

    // region agreement-test
    @Test
    void falsePassesAndFalseFailsAreCountedApart() {
        ScriptedChatModel model = new ScriptedChatModel()
                .answers(verdict(true))       // right
                .answers(verdict(true))       // a false pass: 60 days is not in the extracts
                .answers(verdict(false))      // right
                .answers(verdict(false));     // a false fail: the same fact in other words

        Agreement agreement = JudgeAgreement.measure(new Judge(ChatClient.create(model)), LABELLED);

        assertThat(agreement).isEqualTo(new Agreement(4, 2, 1, 1, 0));
        assertThat(agreement.rate()).isEqualTo(0.5);
    }
    // endregion agreement-test

    @Test
    void aVerdictThatCannotBeParsedIsAnErrorNotADisagreement() {
        ScriptedChatModel model = new ScriptedChatModel()
                .answers(verdict(true)).answers("Yes.").answers(verdict(false)).answers(verdict(true));

        assertThat(JudgeAgreement.measure(new Judge(ChatClient.create(model)), LABELLED))
                .isEqualTo(new Agreement(4, 3, 0, 0, 1));
    }
}
