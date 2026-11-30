package autumn.mapping;

import java.util.Objects;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import autumn.annotation.Auth;

public class MySession {
    private final HttpSession httpSession;
    private HttpServletRequest request;

    public MySession(HttpSession httpSession) {
        this.httpSession = Objects.requireNonNull(httpSession, "httpSession");
    }

    public MySession(HttpServletRequest request) {
        this(Objects.requireNonNull(request, "request").getSession());
        this.request = request;
    }

    /** Rotate before storing a validated login, preserving existing attributes. */
    public void setAttribute(String key, Object value) {
        if (Auth.USER_ATTRIBUTE.equals(key) && value != null && request != null) {
            rotateId();
        }
        httpSession.setAttribute(key, value);
    }

    public Object getAttribute(String key) {
        return httpSession.getAttribute(key);
    }

    public void removeAttribute(String key) {
        httpSession.removeAttribute(key);
    }

    public void invalidate() {
        httpSession.invalidate();
    }

    /** Requires the request-backed session injected by the framework. */
    public String rotateId() {
        if (request == null) {
            throw new IllegalStateException("Session ID rotation requires an HttpServletRequest");
        }
        return request.changeSessionId();
    }

    public void save() {
    }
}
