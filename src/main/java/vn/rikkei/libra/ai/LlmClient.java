package vn.rikkei.libra.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.rikkei.libra.common.BusinessException;

@Component
public class LlmClient {

    private static final long MAX_RETRY_AFTER_SECONDS = 3L;
    private static final long DEFAULT_RETRY_DELAY_MS = 500L;

    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int timeoutSeconds;
    private final HttpClient httpClient;

    public LlmClient(
            ObjectMapper objectMapper,
            @Value("${llm.base-url}") String baseUrl,
            @Value("${llm.api-key:}") String apiKey,
            @Value("${llm.model}") String model,
            @Value("${llm.timeout-seconds:20}") int timeoutSeconds) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model == null ? "" : model.trim();
        this.timeoutSeconds = Math.max(1, timeoutSeconds);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(this.timeoutSeconds))
                .build();
    }

    public String getModel() {
        return model;
    }

    public String chat(String systemPrompt, String userPrompt) {
        String endpoint = (baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl)
                + "/chat/completions";

        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0.2,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)));

        String payload;
        try {
            payload = objectMapper.writeValueAsString(body);
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_UNAVAILABLE", "Không thể tạo yêu cầu tới dịch vụ AI");
        }

        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_UNAVAILABLE", "Cấu hình địa chỉ dịch vụ AI không hợp lệ");
        }

        HttpResponse<String> response = sendWithRateLimitRetry(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_UNAVAILABLE", "Dịch vụ AI tạm thời không phản hồi");
        }

        try {
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
            if (contentNode.isMissingNode() || contentNode.isNull()) {
                return "";
            }
            return contentNode.asText("");
        } catch (IOException ex) {
            return "";
        }
    }

    private HttpResponse<String> sendWithRateLimitRetry(HttpRequest request) {
        HttpResponse<String> response = execute(request);
        if (response.statusCode() != 429) {
            return response;
        }
        long waitMillis = resolveRetryDelayMillis(response);
        if (waitMillis > 0) {
            try {
                Thread.sleep(waitMillis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                        "AI_UNAVAILABLE", "Dịch vụ AI tạm thời không phản hồi");
            }
        }
        return execute(request);
    }

    private HttpResponse<String> execute(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_UNAVAILABLE", "Dịch vụ AI tạm thời không phản hồi");
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_UNAVAILABLE", "Dịch vụ AI tạm thời không phản hồi");
        }
    }

    private long resolveRetryDelayMillis(HttpResponse<String> response) {
        Optional<String> header = response.headers().firstValue("Retry-After");
        if (header.isEmpty()) {
            return DEFAULT_RETRY_DELAY_MS;
        }
        try {
            long seconds = Long.parseLong(header.get().trim());
            if (seconds <= 0) {
                return 0L;
            }
            return Math.min(seconds, MAX_RETRY_AFTER_SECONDS) * 1000L;
        } catch (NumberFormatException ex) {
            return DEFAULT_RETRY_DELAY_MS;
        }
    }
}
