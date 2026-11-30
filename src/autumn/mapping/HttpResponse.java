package autumn.mapping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;

/** Per-request response metadata and an optional ordinary or REST result. */
public final class HttpResponse {
    private int status = 200;
    private final Object body;
    private final Map<String, List<String>> headers = new LinkedHashMap<>();
    private final List<Cookie> cookies = new ArrayList<>();
    private String location;

    public HttpResponse(Object body) {
        this.body = body;
    }

    public HttpResponse status(int status) {
        if (status < 100 || status > 599) {
            throw new IllegalArgumentException("Invalid HTTP status: " + status);
        }
        this.status = status;
        return this;
    }

    public HttpResponse header(String name, String value) {
        validateHeader(name);
        validateHeader(value);
        headers.put(name, new ArrayList<>(List.of(value)));
        return this;
    }

    public HttpResponse addHeader(String name, String value) {
        validateHeader(name);
        validateHeader(value);
        headers.computeIfAbsent(name, key -> new ArrayList<>()).add(value);
        return this;
    }

    public HttpResponse cookie(Cookie cookie) {
        cookies.add(Objects.requireNonNull(cookie, "cookie"));
        return this;
    }

    public static HttpResponse redirect(String location) {
        return redirect(location, 302);
    }

    public static HttpResponse redirect(String location, int status) {
        if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
            throw new IllegalArgumentException("Invalid redirect status: " + status);
        }
        validateHeader(location);
        HttpResponse response = new HttpResponse(null).status(status);
        response.location = location;
        return response;
    }

    private static void validateHeader(String value) {
        Objects.requireNonNull(value, "header");
        if (value.isEmpty() || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Empty header or CR/LF in header");
        }
    }

    public boolean hasHeader(String name) {
        return headers.keySet().stream().anyMatch(name::equalsIgnoreCase);
    }

    public Object getBody() {
        return body;
    }

    public boolean isRedirect() {
        return location != null;
    }

    public void applyTo(HttpServletResponse response) {
        response.setStatus(status);
        headers.forEach((name, values) -> {
            response.setHeader(name, values.get(0));
            for (int i = 1; i < values.size(); i++) {
                response.addHeader(name, values.get(i));
            }
        });
        cookies.forEach(response::addCookie);
        if (location != null) {
            response.setHeader("Location", response.encodeRedirectURL(location));
        }
    }

    public boolean hasNoBody() {
        return status < 200 || status == 204 || status == 205 || status == 304;
    }
}
