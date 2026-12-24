package dev.commercepath.ai.langchain4j;

import dev.commercepath.ai.Claude;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** The LangChain4j twin of ScriptedChatModel: answers written by the test, and a record of every request. */
final class ScriptedLc4jModel implements ChatModel {

    private final Deque<ChatResponse> script = new ArrayDeque<>();
    final List<ChatRequest> requests = new ArrayList<>();

    ScriptedLc4jModel answers(String text) {
        return answers(text, FinishReason.STOP);
    }

    ScriptedLc4jModel answers(String text, FinishReason finishReason) {
        script.add(ChatResponse.builder()
                .aiMessage(AiMessage.from(text))
                .finishReason(finishReason)
                .tokenUsage(new TokenUsage(900, 60))
                .modelName(Claude.MODEL)
                .build());
        return this;
    }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        requests.add(request);
        ChatResponse next = script.poll();
        if (next == null) {
            throw new AssertionError("The model was called more often than the test expected");
        }
        return next;
    }

    String lastSystemText() {
        return requests.getLast().messages().stream()
                .filter(SystemMessage.class::isInstance)
                .map(m -> ((SystemMessage) m).text())
                .findFirst().orElseThrow();
    }

    String lastUserText() {
        return requests.getLast().messages().stream()
                .filter(UserMessage.class::isInstance)
                .map(m -> ((UserMessage) m).singleText())
                .reduce((first, second) -> second).orElseThrow();
    }
}
