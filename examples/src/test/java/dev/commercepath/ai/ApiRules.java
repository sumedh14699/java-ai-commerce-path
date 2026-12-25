package dev.commercepath.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * The request rules for Claude Opus 5.6 that a client library can break without the code saying so. The
 * migration guide says a request that breaks one "can return a 400 error". {@link FakeAnthropicServer} checks every
 * request against them, so a library upgrade that starts sending, say, {@code temperature} fails the tests instead
 * of failing in production.
 *
 * <p>Source: https://platform.claude.com/docs/en/models/opus-5-6/migration-guide, read on 25 December 2026. Rules
 * that change by model apply only when the request names {@link Claude#MODEL}. A fake checks only the rules
 * written here; it is not a substitute for one run against the real API.
 */
public final class ApiRules {

    private ApiRules() {
    }

    private static final Set<String> SAMPLING = Set.of("temperature", "top_p", "top_k");
    /** A keyword some libraries add to schemas. It is not JSON Schema; use anyOf with {"type": "null"}. */
    private static final Set<String> NOT_JSON_SCHEMA = Set.of("nullable");

    /**
     * The problems with one request body. {@code toolUseThinking} maps each tool_use id the fake server has sent
     * to the signatures of the thinking blocks that came before it in the same reply, in order.
     */
    public static List<String> check(JsonNode body, Map<String, List<String>> toolUseThinking) {
        List<String> problems = new ArrayList<>();
        if (!body.path("max_tokens").isNumber()) {
            problems.add("max_tokens is missing");
        }
        if (!Claude.MODEL.equals(body.path("model").asString(""))) {
            return problems;
        }
        for (String name : SAMPLING) {
            if (body.has(name)) {
                problems.add(name + " is sent; Claude Opus 5.6 rejects sampling parameters");
            }
        }
        JsonNode thinking = body.path("thinking");
        if (!thinking.isMissingNode() && !"adaptive".equals(thinking.path("type").asString(""))) {
            problems.add("thinking type " + thinking.path("type") + "; only adaptive is accepted");
        }
        if (thinking.has("budget_tokens")) {
            problems.add("thinking.budget_tokens is sent; it is rejected");
        }
        String choice = body.path("tool_choice").path("type").asString("");
        if (choice.equals("any") || choice.equals("tool")) {
            problems.add("tool_choice " + choice + " forces a tool; only auto and none are accepted");
        }
        JsonNode messages = body.path("messages");
        if (!messages.isEmpty() && "assistant".equals(messages.get(messages.size() - 1).path("role").asString(""))) {
            problems.add("the last message is from the assistant: prefill is rejected");
        }
        for (JsonNode tool : body.path("tools")) {
            if (tool.path("strict").asBoolean(false)) {    // the rule covers strict tools and structured outputs
                schemaKeywords(tool.path("input_schema"), "tool " + tool.path("name").asString("?"), problems);
            }
        }
        schemaKeywords(body.path("output_config").path("format").path("schema"), "output schema", problems);
        thinkingSentBack(messages, toolUseThinking, problems);
        return problems;
    }

    private static void schemaKeywords(JsonNode schema, String where, List<String> problems) {
        if (schema.isObject()) {
            for (Map.Entry<String, JsonNode> entry : schema.properties()) {
                if (NOT_JSON_SCHEMA.contains(entry.getKey())) {
                    problems.add(where + " uses \"" + entry.getKey() + "\", which is not JSON Schema");
                }
                schemaKeywords(entry.getValue(), where, problems);
            }
        } else if (schema.isArray()) {
            for (JsonNode item : schema) {
                schemaKeywords(item, where, problems);
            }
        }
    }

    /**
     * When a conversation goes on after a tool call, the assistant turn that made the call must be sent back with
     * its thinking blocks first, unchanged, signatures included.
     */
    private static void thinkingSentBack(JsonNode messages, Map<String, List<String>> toolUseThinking,
            List<String> problems) {
        for (JsonNode message : messages) {
            if (!"assistant".equals(message.path("role").asString(""))) {
                continue;
            }
            List<String> sentBack = new ArrayList<>();
            boolean beforeToolUse = true;
            for (JsonNode block : message.path("content")) {
                String type = block.path("type").asString("");
                if (type.equals("thinking") && beforeToolUse) {
                    sentBack.add(block.path("signature").asString(""));
                }
                if (type.equals("tool_use")) {
                    beforeToolUse = false;
                    List<String> expected = toolUseThinking.get(block.path("id").asString(""));
                    if (expected != null && !expected.equals(sentBack)) {
                        problems.add("the assistant turn with tool_use " + block.path("id").asString()
                                + " was sent back with thinking signatures " + sentBack + ", not " + expected);
                    }
                }
            }
        }
    }
}
