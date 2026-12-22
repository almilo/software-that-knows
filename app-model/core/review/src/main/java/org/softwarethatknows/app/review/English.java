package org.softwarethatknows.app.review;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

// The English of the generated text: articles, plurals, series, and words for an order or a range.
final class English {

    private English() {}

    // "an item", but "a user" and "a unit".
    static String article(String noun) {
        return (noun.matches("(?i)(?!u[ns][ei])[aeiou].*") ? "an " : "a ") + noun;
    }

    static String plural(String noun) {
        if (noun.matches(".*[^aeiou]y")) return noun.substring(0, noun.length() - 1) + "ies";
        if (noun.matches(".*(s|x|ch|sh)")) return noun + "es";
        return noun + "s";
    }

    static String series(List<String> items, String conjunction) {
        if (items.size() <= 1) return String.join("", items);
        return String.join(", ", items.subList(0, items.size() - 1)) + " " + conjunction + " " + items.getLast();
    }

    // "Last Name" -> "last name"; an abbreviation such as "URL" stays.
    static String lower(String name) {
        if (name.contains(" ")) return Arrays.stream(name.split(" ")).map(English::lower).collect(Collectors.joining(" "));
        if (name.length() > 1 && Character.isUpperCase(name.charAt(1))) return name;
        return name.isEmpty() ? name : Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    static String capital(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    static String direction(String datatype, boolean descending) {
        return switch (datatype) {
            case "string" -> descending ? "in reverse alphabetical sequence" : "in alphabetical sequence";
            case "dateTime", "date" -> descending ? "from the latest to the earliest" : "from the earliest to the latest";
            case "integer", "decimal" -> descending ? "from the largest to the smallest" : "from the smallest to the largest";
            default -> descending ? "in descending sequence" : "in ascending sequence";
        };
    }

    // " of 1 to 60 characters"
    static String range(Optional<String> min, Optional<String> max, String unit) {
        if (min.isPresent() && max.isPresent()) return " of " + min.get() + " to " + max.get() + unit;
        return min.map(m -> " of " + m + " or more" + unit).or(() -> max.map(m -> " of " + m + " or fewer" + unit)).orElse("");
    }

    // "Each hold has exactly one «Item»."
    static String count(String one, String name, int min, Optional<Integer> max) {
        if (max.isEmpty()) return capital(article(one)) + " has " + (min == 0 ? "zero or more" : min + " or more") + " values " + name + ".";
        if (max.get() > 1) return capital(article(one)) + " has " + min + " to " + max.get() + " values " + name + ".";
        return (min == 1 ? "Each " + one + " has exactly one " : capital(article(one)) + " has zero or one ") + name + ".";
    }
}
