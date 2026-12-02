import autumn.http.HttpClientHelper;
import autumn.http.HttpStatusException;
import autumn.utils.Json;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

public class JsonHttpTest {
    static class Item { String name; int count; }
    static final TypeToken<List<Item>> ITEMS = new TypeToken<List<Item>>() {};

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        String json = "[{\"name\":\"été\",\"count\":2}]";
        List<Item> items = Json.fromJson(json, ITEMS);
        check(items.get(0).count == 2 && items.get(0).name.equals("été"));
        Map<String, List<Item>> nested = Json.fromJson("{\"items\":" + json + "}",
            new TypeToken<Map<String, List<Item>>>() {});
        check(nested.get("items").get(0).count == 2);
        check(Json.fromJson(Json.toJson(items.get(0)), Item.class).name.equals("été"));
        check(Json.toJson(null).equals("null") && Json.fromJson("null", Item.class) == null);
        check(Json.fromJson("true", Boolean.class));
        try { Json.fromJson("{", Item.class); throw new AssertionError(); }
        catch (JsonParseException expected) {}

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/items", exchange -> {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("X-Test", "response");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/echo", exchange -> {
            boolean valid = exchange.getRequestMethod().equals("POST")
                && "secret".equals(exchange.getRequestHeaders().getFirst("X-Token"))
                && exchange.getRequestHeaders().getFirst("Content-Type").startsWith("application/json");
            byte[] body = exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(valid ? 201 : 400, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/error", exchange -> {
            byte[] body = "unavailable".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(503, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/empty", exchange -> {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.createContext("/form", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            boolean valid = exchange.getRequestMethod().equals("POST")
                && exchange.getRequestHeaders().getFirst("Content-Type")
                    .startsWith("application/x-www-form-urlencoded");
            exchange.getResponseHeaders().set("X-Token",
                String.valueOf(exchange.getRequestHeaders().getFirst("X-Token")));
            exchange.sendResponseHeaders(valid ? 200 : 400, body.length == 0 ? -1 : body.length);
            if (body.length > 0) exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().set("Location", "/items");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            HttpClientHelper client = new HttpClientHelper();
            var response = client.get(base + "/items");
            check(response.statusCode() == 200 && response.body().equals(json));
            check(response.headers().firstValue("X-Test").orElse("").equals("response"));
            check(client.getJson(base + "/items", ITEMS).get(0).count == 2);
            Item echoed = client.postJson(base + "/echo", items.get(0),
                Map.of("X-Token", "secret"), TypeToken.get(Item.class));
            check(echoed.name.equals("été") && echoed.count == 2);
            check(client.get(base + "/error").statusCode() == 503);
            try { client.getJson(base + "/error", Item.class); throw new AssertionError(); }
            catch (HttpStatusException expected) {
                check(expected.getResponse().statusCode() == 503);
                check(expected.getResponse().body().equals("unavailable"));
            }
            check(client.getJson(base + "/empty", Item.class) == null);
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("clé &=", "été +&=/?");
            fields.put("empty", "");
            var form = client.postForm(base + "/form", fields, Map.of("X-Token", "secret"));
            check(form.statusCode() == 200);
            check(form.body().equals("cl%C3%A9+%26%3D=%C3%A9t%C3%A9+%2B%26%3D%2F%3F&empty="));
            check(form.headers().firstValue("X-Token").orElse("").equals("secret"));
            check(client.postForm(base + "/form", Map.of()).body().isEmpty());
            var sent = client.send(HttpRequest.newBuilder(URI.create(base + "/items")).build());
            check(HttpClientHelper.checkStatus(sent) == sent);
            check(HttpClientHelper.checkStatus(client.get(base + "/empty")).statusCode() == 204);
            for (String path : List.of("/error", "/redirect")) {
                var failed = client.send(HttpRequest.newBuilder(URI.create(base + path)).build());
                try { HttpClientHelper.checkStatus(failed); throw new AssertionError(); }
                catch (HttpStatusException expected) {
                    check(expected.getResponse() == failed);
                }
            }
            try { new HttpClientHelper(HttpClient.newHttpClient(), Duration.ZERO); throw new AssertionError(); }
            catch (IllegalArgumentException expected) {}
        } finally {
            server.stop(0);
        }
        System.out.println("JSON and HTTP checks passed");
    }
}
