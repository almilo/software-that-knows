package org.softwarethatknows.app.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

// The claim of the approach: no code of the core or of a stack generator names a part of any
// domain. Each domain lists its words in domains/<domain>/model/domain-words.txt.
class NoDomainTest {

    // The module runs in core/engine.
    static final Path ROOT = Path.of("../..");

    @Test
    void noCodeOfTheCoreOrOfAStackNamesAPartOfADomain() throws IOException {
        var words = words();
        if (words.isEmpty()) return; // no domain yet
        var pattern = Pattern.compile("(?i)" + String.join("|", words));
        var found = new ArrayList<String>();
        for (var folder : List.of(ROOT.resolve("core"), ROOT.resolve("stacks"))) {
            try (var files = Files.walk(folder)) {
                for (var file : files.filter(NoDomainTest::isCode).filter(Files::isRegularFile).toList()) {
                    var lines = Files.readAllLines(file);
                    for (int i = 0; i < lines.size(); i++)
                        if (pattern.matcher(lines.get(i)).find())
                            found.add(ROOT.relativize(file) + ":" + (i + 1) + " " + lines.get(i).strip());
                }
            }
        }
        assertEquals(List.of(), found);
    }

    // The code of a module of Maven, or of the runtime of a stack without what others wrote.
    private static boolean isCode(Path file) {
        var path = file.toString();
        return path.contains("/src/main/") || path.contains("/runtime/") && !path.contains("/node_modules/") && !path.endsWith(".lock");
    }

    // The words of every domain; a line that starts with # is a comment.
    private static List<String> words() throws IOException {
        if (!Files.isDirectory(ROOT.resolve("domains"))) return List.of();
        try (var domains = Files.list(ROOT.resolve("domains"))) {
            var result = new ArrayList<String>();
            for (var file : domains.map(d -> d.resolve("model/domain-words.txt")).filter(Files::exists).sorted().toList())
                Files.readAllLines(file).stream()
                        .map(String::strip)
                        .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                        .map(Pattern::quote)
                        .forEach(result::add);
            return result;
        }
    }
}
