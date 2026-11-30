import autumn.annotation.Auth;
import autumn.annotation.WebApiRest;
import autumn.binding.RequestBinder;
import autumn.listener.FrontControllerListener;
import autumn.mapping.*;
import autumn.rendering.ResponseRenderer;
import autumn.servlet.FrontControllerServlet;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

public class FrameworkFeaturesTest {
    interface Handler { Object call(String name, Object[] args); }
    @SuppressWarnings("unchecked")
    static <T> T proxy(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
            (p, m, a) -> handler.call(m.getName(), a));
    }
    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }
    @Auth(roles = "ADMIN")
    public static class Admin {
        int calls;
        @Auth @WebApiRest
        public String route() { calls++; return "true"; }
        public void login(MySession session) {}
    }
    static class Servlet extends FrontControllerServlet {
        void run(HttpServletRequest req, HttpServletResponse res) throws Exception {
            processRequest(req, res);
        }
    }
    public static void main(String[] args) throws Exception {
        Map<String, Object> attributes = new HashMap<>();
        int[] rotations = {0};
        boolean[] invalid = {false};
        HttpSession session = proxy(HttpSession.class, (name, a) -> {
            if (invalid[0]) throw new IllegalStateException();
            switch (name) {
                case "getAttribute": return attributes.get(a[0]);
                case "setAttribute": attributes.put((String)a[0], a[1]); break;
                case "removeAttribute": attributes.remove(a[0]); break;
                case "invalidate": attributes.clear(); invalid[0] = true; break;
            }
            return null;
        });
        HttpServletRequest req = proxy(HttpServletRequest.class, (name, a) -> {
            switch (name) {
                case "getSession": return session;
                case "changeSessionId": rotations[0]++; return "new-id";
                case "getRequestURI": return "/admin";
                case "getContextPath": return "";
                case "getMethod": return "POST";
            }
            return null;
        });
        int[] status = {200};
        Map<String, List<String>> headers = new HashMap<>();
        List<Cookie> cookies = new ArrayList<>();
        StringWriter body = new StringWriter();
        HttpServletResponse res = proxy(HttpServletResponse.class, (name, a) -> {
            switch (name) {
                case "setStatus": status[0] = (Integer)a[0]; break;
                case "setHeader": headers.put((String)a[0], new ArrayList<>(List.of((String)a[1]))); break;
                case "addHeader": headers.get(a[0]).add((String)a[1]); break;
                case "addCookie": cookies.add((Cookie)a[0]); break;
                case "encodeRedirectURL": return a[0];
                case "getWriter": return new PrintWriter(body);
            }
            return null;
        });
        ResponseRenderer renderer = new ResponseRenderer(null, Map.of(), List.of());
        renderer.renderResult(req, res, new HttpResponse(Map.of("ok", true)).status(201)
            .header("X-Test", "one").addHeader("X-Test", "two")
            .cookie(new Cookie("theme", "dark")), true);
        check(status[0] == 201 && body.toString().equals("{\"ok\":true}"));
        check(headers.get("X-Test").equals(List.of("one", "two")) && cookies.size() == 1);
        body.getBuffer().setLength(0);
        renderer.renderResult(req, res, HttpResponse.redirect("/login", 303), true);
        check(status[0] == 303 && headers.get("Location").equals(List.of("/login")) && body.toString().isEmpty());
        renderer.renderResult(req, res, new HttpResponse("ignored").status(204), true);
        check(status[0] == 204 && body.toString().isEmpty());
        try { HttpResponse.redirect("/bad\r\nInjected: yes"); throw new AssertionError(); }
        catch (IllegalArgumentException expected) {}

        MySession injected = (MySession)new RequestBinder().bindArguments(
            Admin.class.getMethod("login", MySession.class), req)[0];
        injected.setAttribute("cart", "preserved");
        injected.setAttribute(Auth.USER_ATTRIBUTE, "alice");
        check(rotations[0] == 1 && "preserved".equals(injected.getAttribute("cart")));
        check("new-id".equals(injected.rotateId()) && rotations[0] == 2);

        Admin admin = new Admin();
        Mapping mapping = new Mapping(Admin.class.getName(), "route");
        mapping.setMethod(Admin.class.getMethod("route"));
        Map<String, Object> contextAttributes = Map.of(
            "routes", Map.of(new UrlKey("/admin", "POST"), mapping),
            "views", List.of(), FrontControllerListener.CONTROLLERS_ATTRIBUTE, Map.of(Admin.class, admin));
        ServletContext context = proxy(ServletContext.class, (name, a) ->
            name.equals("getAttribute") ? contextAttributes.get(a[0]) : null);
        ServletConfig config = proxy(ServletConfig.class, (name, a) ->
            name.equals("getServletContext") ? context : null);
        Servlet servlet = new Servlet();
        servlet.init(config);
        attributes.remove(Auth.USER_ATTRIBUTE);
        servlet.run(req, res);
        check(status[0] == 401 && admin.calls == 0);
        attributes.put(Auth.USER_ATTRIBUTE, "alice");
        attributes.put(Auth.ROLE_ATTRIBUTE, "USER");
        servlet.run(req, res);
        check(status[0] == 403 && admin.calls == 0);
        attributes.put(Auth.ROLE_ATTRIBUTE, "ADMIN");
        status[0] = 200;
        servlet.run(req, res);
        check(status[0] == 200 && admin.calls == 1);
        injected.invalidate();
        check(attributes.isEmpty());
        servlet.run(req, res);
        check(status[0] == 401 && admin.calls == 1);
        System.out.println("Framework feature checks passed");
    }
}
