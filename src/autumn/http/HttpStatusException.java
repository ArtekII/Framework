package autumn.http;

import java.io.IOException;
import java.net.http.HttpResponse;

/** A non-2xx response rejected by the shared HTTP status checker. */
public final class HttpStatusException extends IOException {
    private final HttpResponse<String> response;

    public HttpStatusException(HttpResponse<String> response) {
        super("HTTP request failed with status " + response.statusCode());
        this.response = response;
    }

    public HttpResponse<String> getResponse() {
        return response;
    }
}
