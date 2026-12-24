package dev.commercepath.ai.springai;

import dev.commercepath.ai.Claude;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * A chat model that gives answers written by the test, in order, and keeps every prompt it was sent. It shows
 * what our code does with an answer; it says nothing about how well a real model would answer.
 */
public final class ScriptedChatModel implements ChatModel {

    private record Scripted(String text, String finishReason, int promptTokens, int completionTokens,
            int failAfterPieces) {
    }

    private static final int QUIET = -2;

    private final Deque<Scripted> script = new ArrayDeque<>();
    public final List<Prompt> prompts = new ArrayList<>();

    public ScriptedChatModel answers(String text) {
        return answers(text, "end_turn", 900, 60);
    }

    public ScriptedChatModel answers(String text, String finishReason, int promptTokens, int completionTokens) {
        script.add(new Scripted(text, finishReason, promptTokens, completionTokens, -1));
        return this;
    }

    /** A streamed answer whose connection breaks after the given number of pieces. */
    public ScriptedChatModel breaksAfter(String text, int pieces) {
        script.add(new Scripted(text, "end_turn", 900, 60, pieces));
        return this;
    }

    /** A streamed answer that never sends anything. */
    public ScriptedChatModel goesQuiet() {
        script.add(new Scripted("", "end_turn", 900, 0, QUIET));
        return this;
    }

    public String lastUserText() {
        return prompts.getLast().getUserMessage().getText();
    }

    public String lastSystemText() {
        return prompts.getLast().getSystemMessage().getText();
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        Scripted s = next();
        return response(s.text(), s);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        prompts.add(prompt);
        Scripted s = next();
        if (s.failAfterPieces() == QUIET) {
            return Flux.never();
        }
        List<String> pieces = pieces(s.text());
        if (s.failAfterPieces() < 0) {
            return Flux.fromIterable(pieces).map(p -> response(p, s));
        }
        return Flux.fromIterable(pieces.subList(0, s.failAfterPieces()))
                .map(p -> response(p, s))
                .concatWith(Flux.error(new IllegalStateException("connection reset")));
    }

    private Scripted next() {
        Scripted s = script.poll();
        if (s == null) {
            throw new AssertionError("The model was called more often than the test expected");
        }
        return s;
    }

    private static ChatResponse response(String text, Scripted s) {
        Generation generation = new Generation(new AssistantMessage(text),
                ChatGenerationMetadata.builder().finishReason(s.finishReason()).build());
        ChatResponseMetadata metadata = ChatResponseMetadata.builder()
                .model(Claude.MODEL)
                .usage(new DefaultUsage(s.promptTokens(), s.completionTokens()))
                .build();
        return new ChatResponse(List.of(generation), metadata);
    }

    /** Words with the space after each, the way a stream sends small pieces of text. */
    private static List<String> pieces(String text) {
        List<String> pieces = new ArrayList<>();
        for (String word : text.split("(?<= )")) {
            pieces.add(word);
        }
        return pieces;
    }
}
