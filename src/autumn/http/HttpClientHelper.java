package autumn.http;

import autumn.utils.Json;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Reusable synchronous HTTP client. Requires Java 11 or later. */
public final class HttpClientHelper {
    private final HttpClient client;
    private final Duration timeout;

    public HttpClientHelper() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
            Duration.ofSeconds(30));
    }

    /** Custom clients can configure TLS, proxies, authentication and redirects. */
    public HttpClientHelper(HttpClient client, Duration timeout) {
        this.client = Objects.requireNonNull(client, "client");
        this.timeout = Objects.requireNonNull(timeout, "timeout");
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
    }

    public HttpResponse<String> get(String url) throws IOException, InterruptedException {
        return get(url, Map.of());
    }

    public HttpResponse<String> get(String url, Map<String, String> headers)
            throws IOException, InterruptedException {
        return send(request(url, headers).GET().build());
    }

    /** Serializes the body as JSON, including strings and null. */
    public HttpResponse<String> post(String url, Object body)
            throws IOException, InterruptedException {
        return post(url, body, Map.of());
    }

    public HttpResponse<String> post(String url, Object body, Map<String, String> headers)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = request(url, headers);
        if (headers.keySet().stream().noneMatch("Content-Type"::equalsIgnoreCase)) {
            builder.header("Content-Type", "application/json; charset=UTF-8");
        }
        return send(builder.POST(HttpRequest.BodyPublishers.ofString(
            Json.toJson(body), StandardCharsets.UTF_8)).build());
    }

    /** Submits UTF-8 URL-encoded fields. Null keys and values are rejected. */
    public HttpResponse<String> postForm(String url, Map<String, String> fields)
            throws IOException, InterruptedException {
        return postForm(url, fields, Map.of());
    }

    public HttpResponse<String> postForm(String url, Map<String, String> fields,
                                         Map<String, String> headers)
            throws IOException, InterruptedException {
        String body = Objects.requireNonNull(fields, "fields").entrySet().stream()
            .map(entry -> URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8)
                + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
            .collect(Collectors.joining("&"));
        HttpRequest.Builder builder = request(url, headers);
        if (headers.keySet().stream().noneMatch("Content-Type"::equalsIgnoreCase)) {
            builder.header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        }
        return send(builder.POST(HttpRequest.BodyPublishers.ofString(
            body, StandardCharsets.UTF_8)).build());
    }

    /** Escape hatch for arbitrary methods, bodies and per-request options. */
    public HttpResponse<String> send(HttpRequest request) throws IOException, InterruptedException {
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    public <T> T getJson(String url, Class<T> type) throws IOException, InterruptedException {
        return getJson(url, TypeToken.get(type));
    }

    public <T> T getJson(String url, TypeToken<T> type) throws IOException, InterruptedException {
        return getJson(url, Map.of(), type);
    }

    public <T> T getJson(String url, Map<String, String> headers, TypeToken<T> type)
            throws IOException, InterruptedException {
        Objects.requireNonNull(type, "type");
        return Json.fromJson(checkStatus(get(url, headers)).body(), type);
    }

    public <T> T postJson(String url, Object body, Class<T> type)
            throws IOException, InterruptedException {
        return postJson(url, body, TypeToken.get(type));
    }

    public <T> T postJson(String url, Object body, TypeToken<T> type)
            throws IOException, InterruptedException {
        return postJson(url, body, Map.of(), type);
    }

    public <T> T postJson(String url, Object body, Map<String, String> headers, TypeToken<T> type)
            throws IOException, InterruptedException {
        Objects.requireNonNull(type, "type");
        return Json.fromJson(checkStatus(post(url, body, headers)).body(), type);
    }

    private HttpRequest.Builder request(String url, Map<String, String> headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(timeout);
        builder.header("Accept", "application/json");
        headers.forEach(builder::setHeader);
        return builder;
    }

    /** Returns the same response for 2xx; otherwise preserves it in the exception. */
    public static HttpResponse<String> checkStatus(HttpResponse<String> response)
            throws HttpStatusException {
        Objects.requireNonNull(response, "response");
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new HttpStatusException(response);
        }
        return response;
    }
}
