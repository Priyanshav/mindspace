package com.mindspace.common.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * Talks to any service that speaks the OpenAI chat-completions API.
 *
 * <p>That shape is a de facto standard, so this one class covers Groq (free
 * tier, and the configured default), OpenAI, Together, Fireworks, and a local
 * Ollama. Switching between them is a base URL, a model name and a key.
 *
 * <p><b>Written with the JDK's own HTTP client rather than an SDK.</b> The
 * request is one JSON object and the response is one field deep. Pulling in a
 * vendor SDK for that would add a dependency, a version to keep up with, and a
 * layer of abstraction over something already this small.
 *
 * <h2>What this class deliberately does not do</h2>
 *
 * <p>It does not retry. A chatbot reply that takes twenty seconds because of
 * three silent retries is worse than a quick "I couldn't reach the assistant" -
 * the person is sitting looking at a spinner. It fails fast and the caller
 * decides.
 *
 * <p>It does not log message bodies, at any level. Those are private health
 * conversations, and a debug log is exactly the kind of place they end up
 * living forever.
 */
public class OpenAiCompatibleChatProvider implements AiChatProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleChatProvider.class);

    /**
     * How long to wait for a reply.
     *
     * <p>Twenty seconds. Long enough for a slow model on a long conversation,
     * short enough that a hung provider does not tie up a request thread for
     * minutes.
     */
    private static final Duration REMOTE_REQUEST_TIMEOUT = Duration.ofSeconds(20);
    private static final Duration LOCAL_REQUEST_TIMEOUT = Duration.ofSeconds(120);

    /**
     * Caps the reply length.
     *
     * <p>Both to control cost and because a wall of text is not what somebody
     * in distress needs to read. Local reasoning models (e.g. Qwen3 on Ollama)
     * spend part of this budget on internal reasoning tokens before emitting
     * visible content, so local endpoints get a larger budget.
     */
    private static final int MAX_REPLY_TOKENS = 600;
    private static final int LOCAL_MAX_REPLY_TOKENS = 2048;

    /**
     * Lower than a typical default of 1.0.
     *
     * <p>Higher values make the model more inventive, and inventiveness is not
     * a virtue in a mental health context. This trades interesting phrasing for
     * predictability.
     */
    private static final double TEMPERATURE = 0.6;

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final Duration requestTimeout;
    private final int maxTokens;

    public OpenAiCompatibleChatProvider(ObjectMapper objectMapper,
                                        String baseUrl,
                                        String apiKey,
                                        String model) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        boolean local = isLocalEndpoint(this.baseUrl);
        this.requestTimeout = local ? LOCAL_REQUEST_TIMEOUT : REMOTE_REQUEST_TIMEOUT;
        this.maxTokens = local ? LOCAL_MAX_REPLY_TOKENS : MAX_REPLY_TOKENS;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    private static boolean isLocalEndpoint(String url) {
        try {
            String host = URI.create(url).getHost();
            return "localhost".equalsIgnoreCase(host)
                    || "127.0.0.1".equals(host)
                    || "::1".equals(host);
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    public String reply(List<AiChatMessage> conversation) {

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(requestTimeout)
                    .POST(HttpRequest.BodyPublishers.ofString(buildRequestBody(conversation)))
                    .build();

            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                // The status code is logged; the body is not, because a failed
                // request often echoes back the prompt that caused it.
                log.error("AI provider returned status {}", response.statusCode());
                throw new AiUnavailableException(
                        "The assistant is unavailable right now. Please try again shortly.");
            }

            return extractReply(response.body());

        } catch (AiUnavailableException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            // Restore the flag rather than swallowing it. Clearing an interrupt
            // and not re-setting it stops shutdown from working properly.
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("The assistant request was interrupted.");
        } catch (Exception ex) {
            log.error("AI provider call failed: {}", ex.getClass().getSimpleName());
            throw new AiUnavailableException(
                    "The assistant is unavailable right now. Please try again shortly.");
        }
    }

    /** Builds the request body with Jackson rather than string concatenation. */
    private String buildRequestBody(List<AiChatMessage> conversation) throws Exception {

        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", model);
        root.put("temperature", TEMPERATURE);
        root.put("max_tokens", maxTokens);

        ArrayNode messages = root.putArray("messages");
        for (AiChatMessage message : conversation) {
            ObjectNode node = messages.addObject();
            node.put("role", message.role());
            // Built as a JSON node, so a message containing quotes, newlines or
            // braces is escaped properly. Hand-assembled JSON breaks the first
            // time somebody types a double quote.
            node.put("content", message.body());
        }

        return objectMapper.writeValueAsString(root);
    }

    /** Pulls the reply text out of the response. */
    private String extractReply(String responseBody) throws Exception {

        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode choices = root.path("choices");

        if (!choices.isArray() || choices.isEmpty()) {
            throw new AiUnavailableException(
                    "The assistant returned an empty reply. Please try again.");
        }

        String content = choices.get(0).path("message").path("content").asText("");
        // Strip inline thinking tags if a local reasoning model emits them inside content.
        content = content.replaceAll("(?s)<think>.*?</think>", "");
        int closingThink = content.indexOf("</think>");
        if (closingThink >= 0) {
            content = content.substring(closingThink + "</think>".length());
        }
        if (content.isBlank()) {
            throw new AiUnavailableException(
                    "The assistant returned an empty reply. Please try again.");
        }
        return content.trim();
    }

    @Override
    public String providerName() {
        return "OpenAI-compatible (" + baseUrl + ", model " + model + ")";
    }
}
