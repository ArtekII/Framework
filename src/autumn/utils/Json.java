package autumn.utils;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.Objects;

/** Shared, thread-safe JSON conversion, independent of the servlet container. */
public final class Json {
    private static final Gson GSON = new Gson();

    private Json() {}

    public static String toJson(Object value) {
        return GSON.toJson(value);
    }

    public static <T> T fromJson(String json, Class<T> type) {
        return GSON.fromJson(Objects.requireNonNull(json, "json"),
            Objects.requireNonNull(type, "type"));
    }

    public static <T> T fromJson(String json, TypeToken<T> type) {
        return GSON.fromJson(Objects.requireNonNull(json, "json"),
            Objects.requireNonNull(type, "type"));
    }

    /** Prefer TypeToken when the compiler should check the result type. */
    public static <T> T fromJson(String json, Type type) {
        return GSON.fromJson(Objects.requireNonNull(json, "json"),
            Objects.requireNonNull(type, "type"));
    }
}
