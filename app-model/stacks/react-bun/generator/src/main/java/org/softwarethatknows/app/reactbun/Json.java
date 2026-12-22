package org.softwarethatknows.app.reactbun;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.apache.jena.atlas.json.JsonArray;
import org.apache.jena.atlas.json.JsonBoolean;
import org.apache.jena.atlas.json.JsonNumber;
import org.apache.jena.atlas.json.JsonObject;
import org.apache.jena.atlas.json.JsonString;
import org.apache.jena.atlas.json.JsonValue;

// Records, lists and maps as JSON. An Optional without a value is left out. The formatter of the project gives the
// text its layout.
final class Json {

    private Json() {}

    static String text(Object value) {
        return json(value).toString();
    }

    private static JsonValue json(Object value) {
        return switch (value) {
            case String text -> new JsonString(text);
            case Boolean bool -> new JsonBoolean(bool);
            case Number number -> JsonNumber.value(number.longValue());
            case Record record -> object(Arrays.stream(record.getClass().getRecordComponents()).map(component -> {
                try {
                    return new Entry(component.getName(), component.getAccessor().invoke(record));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }));
            case Map<?, ?> map -> object(map.entrySet().stream().map(pair -> new Entry(pair.getKey().toString(), pair.getValue())));
            case List<?> list -> {
                var array = new JsonArray();
                list.forEach(item -> array.add(json(item)));
                yield array;
            }
            default -> throw new IllegalArgumentException("No JSON for " + value.getClass());
        };
    }

    private record Entry(String name, Object value) {}

    private static JsonObject object(Stream<Entry> entries) {
        var object = new JsonObject();
        entries.forEach(entry -> {
            if (entry.value() instanceof Optional<?> optional) optional.ifPresent(value -> object.put(entry.name(), json(value)));
            else object.put(entry.name(), json(entry.value()));
        });
        return object;
    }
}
