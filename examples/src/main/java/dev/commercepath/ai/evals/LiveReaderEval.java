package dev.commercepath.ai.evals;

import dev.commercepath.ai.basics.ModelPrice;
import dev.commercepath.ai.evals.EvalRun.Report;
import dev.commercepath.ai.springai.ClaudeModels;
import dev.commercepath.ai.springai.RequestReader;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;

/**
 * Runs the request reader's eval set against the real model. It costs money, so it is never part of the build or
 * the tests: start it by hand, with a key, a model and a limit in dollars.
 */
public final class LiveReaderEval {

    static final Map<String, ModelPrice> PRICES = List.of(ModelPrice.OPUS_5_6, ModelPrice.SONNET_5_6,
            ModelPrice.HAIKU_5_5).stream().collect(Collectors.toMap(ModelPrice::model, Function.identity()));

    // region main
    public static void main(String[] args) {
        String model = args.length > 0 ? args[0] : ModelPrice.OPUS_5_6.model();
        BigDecimal limitUsd = new BigDecimal(args.length > 1 ? args[1] : "0.50");
        int trials = args.length > 2 ? Integer.parseInt(args[2]) : 3;
        ModelPrice price = PRICES.get(model);
        if (price == null) {
            throw new IllegalArgumentException("No price for " + model + ": add it to ModelPrice first");
        }
        AnthropicChatModel chosen = withModel(ClaudeModels.fromEnvironment(), model);   // fails without a key
        Report report = run(chosen, price, limitUsd, trials, System.out);
        System.out.println(report.toJson());   // keep it: the next run is compared with this one
    }

    /** The lessons' model settings, for another model. */
    static AnthropicChatModel withModel(AnthropicChatModel base, String model) {
        return AnthropicChatModel.builder().options(base.getOptions().mutate().model(model).build()).build();
    }

    static Report run(ChatModel model, ModelPrice price, BigDecimal limitUsd, int trials, PrintStream out) {
        EvalBudget budget = new EvalBudget(limitUsd, price);
        RequestReader reader = new RequestReader(ChatClient.builder(model).defaultAdvisors(budget).build(),
                ReaderEvalSet.CLOCK);
        out.println("Up to " + ReaderEvalSet.CASES.size() * trials + " calls to " + price.model()
                + ". The run stops when it has spent $" + limitUsd + ".");
        Report report = new EvalRun("reader on " + price.model(), trials, budget, ObservationRegistry.NOOP,
                Tracer.NOOP).run(ReaderEvalSet.CASES, c -> ReaderGrader.grade(c, reader.read(c.text())));
        report.summary().forEach(out::println);
        return report;
    }
    // endregion main

    private LiveReaderEval() {
    }
}
