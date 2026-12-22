package org.softwarethatknows.app.springvaadin;

import com.samskivert.mustache.DefaultCollector;
import com.samskivert.mustache.Mustache;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Optional;

// The Java files of the stack as Mustache templates (the resources beside this class). In a template,
// {{name}} is a text for a name or a string literal of Java, and {{{name}}} is Java as it is.
final class Templates {

    // A section of an Optional is written for its value, or not at all.
    private static final Mustache.Compiler MUSTACHE = Mustache.compiler().withEscaper(Templates::escape).strictSections(true)
            .withCollector(new DefaultCollector() {
                @Override
                public Iterator<?> toIterator(Object value) {
                    return value instanceof Optional<?> optional ? optional.stream().iterator() : super.toIterator(value);
                }
            });

    private Templates() {}

    // values: a record, or a map; a template also reads the names of common.
    static String render(String template, Object values, Object common) {
        try (var in = Templates.class.getResourceAsStream(template + ".java.mustache")) {
            var text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            var result = new StringWriter();
            MUSTACHE.compile(text).execute(values, common, result);
            return result.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // A text inside a string literal of Java.
    static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    static String lowerFirst(String name) {
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    static String upperFirst(String name) {
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
