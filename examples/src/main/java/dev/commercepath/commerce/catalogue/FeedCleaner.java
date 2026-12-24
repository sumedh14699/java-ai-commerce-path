package dev.commercepath.commerce.catalogue;

import static java.util.Map.entry;

import dev.commercepath.commerce.catalogue.Product.Axis;
import dev.commercepath.commerce.catalogue.Product.Variant;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a supplier's feed into products the shop can list, and rejections a person can fix. The categories, colours
 * and size range are this example's own shop rules, not a standard.
 */
public final class FeedCleaner {

    /** One row as the supplier sent it: every field is raw text, and any of them may be missing. */
    public record FeedRow(int line, String sku, String style, String name, String brand, String category,
            String size, String colour, String barcode) {}

    /** A row, or a whole product, that the shop will not list yet, with every reason found. */
    public record Rejection(List<Integer> lines, List<String> problems) {}

    public record Result(List<Product> products, List<Rejection> rejections) {}

    /** A row that passed every check on its own. Whether its product is consistent is checked later. */
    record CleanRow(int line, String style, String name, String brand, String category, Variant variant) {}

    private static final Map<String, String> CATEGORIES = Map.of(
            "footwear > running", "running shoes",
            "footwear > walking", "walking shoes",
            "accessories > bottles", "water bottles");

    private static final Map<String, Set<Axis>> AXES = Map.of(
            "running shoes", EnumSet.of(Axis.SIZE, Axis.COLOUR),
            "walking shoes", EnumSet.of(Axis.SIZE, Axis.COLOUR),
            "water bottles", EnumSet.of(Axis.COLOUR));

    private static final Map<String, String> COLOURS = Map.ofEntries(
            entry("black", "black"), entry("blk", "black"),
            entry("white", "white"), entry("wht", "white"),
            entry("grey", "grey"), entry("gray", "grey"),
            entry("navy", "navy"), entry("navy blue", "navy"),
            entry("red", "red"), entry("blue", "blue"), entry("green", "green"));

    private FeedCleaner() {}

    // region tidy
    /**
     * One form for accented letters, one ordinary space, no invisible marks: the same
     * text however it was typed.
     */
    static String tidy(String raw) {
        if (raw == null) {
            return null;
        }
        // NFC, not NFKC: it joins "e" + accent into "é",
        // but leaves characters such as "½" as they are
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC)
                // a byte order mark, which some spreadsheet exports put at the start
                .replace("\uFEFF", "")
                // a zero-width space; the joiners U+200C and U+200D stay,
                // because Indian scripts use them
                .replace("\u200B", "")
                // tabs, line breaks and no-break spaces become one ordinary space
                .replaceAll("[\\s\\u00A0\\u2007\\u202F]+", " ")
                .strip();
        return text.isEmpty() ? null : text;
    }
    // endregion tidy

    // region size
    private static final Pattern UK_SIZE = Pattern.compile("(?:uk ?)?(\\d{1,2})(?:\\.([05]))?(?: ?uk)?");

    /**
     * "UK 9", "uk9", "9 UK" and "9.0" are all size "9"; "9½" and "9 1/2" are both "9.5".
     */
    static String shoeSize(String raw, List<String> problems) {
        // read the half before anything else can change "½"
        String text = raw.toLowerCase(Locale.ROOT).replaceAll(" ?½| 1/2", ".5");
        Matcher size = UK_SIZE.matcher(text);
        if (!size.matches()) {
            problems.add("size '" + raw + "' is not a UK size");
            return null;
        }
        int whole = Integer.parseInt(size.group(1));
        boolean half = "5".equals(size.group(2));
        // this shop's range; the check also catches sizes mangled by a broken export
        if (whole < 3 || whole > 13 || whole == 13 && half) {
            problems.add("size '" + raw + "' is outside the shop's range, UK 3 to 13");
            return null;
        }
        return half ? whole + ".5" : String.valueOf(whole);
    }
    // endregion size

    static String colour(String raw, List<String> problems) {
        String colour = COLOURS.get(raw.toLowerCase(Locale.ROOT));
        if (colour == null) {
            problems.add("colour '" + raw + "' is not in the shop's colour list");
        }
        return colour;
    }

    // region row
    /**
     * Checks one row on its own and collects every problem, so the supplier can fix them
     * all in one go.
     */
    static CleanRow cleanRow(FeedRow row, List<String> problems) {
        String sku = required(row.sku(), "SKU", problems);
        String style = required(row.style(), "style", problems);
        String name = required(row.name(), "name", problems);
        String brand = required(row.brand(), "brand", problems);
        String path = tidy(row.category());
        // "Footwear>Running" and "footwear > running" are one supplier category
        String category = path == null ? null
                : CATEGORIES.get(path.toLowerCase(Locale.ROOT).replaceAll(" ?> ?", " > "));
        if (category == null) {
            problems.add(path == null ? "category is missing" : "category '" + path + "' has no shop category");
            return null;
        }
        String size = axisValue(Axis.SIZE, row.size(), category, problems);
        String colour = axisValue(Axis.COLOUR, row.colour(), category, problems);
        String barcode = barcode(row.barcode(), problems);
        if (!problems.isEmpty()) {
            return null;
        }
        return new CleanRow(row.line(), style, name, brand, category, new Variant(sku, size, colour, barcode));
    }

    private static String axisValue(Axis axis, String raw, String category, List<String> problems) {
        String text = tidy(raw);
        String field = axis.name().toLowerCase(Locale.ROOT);
        if (!AXES.get(category).contains(axis)) {
            if (text != null) {
                problems.add(category + " have no " + field + ", but this row gives '" + text + "'");
            }
            return null;
        }
        if (text == null) {
            problems.add(field + " is missing");
            return null;
        }
        return axis == Axis.SIZE ? shoeSize(text, problems) : colour(text, problems);
    }

    /** A barcode is text made of digits. As a number it would lose any leading zero. */
    private static String barcode(String raw, List<String> problems) {
        String text = tidy(raw);
        if (text == null) {
            return null;
        }
        String digits = text.replace(" ", "");
        if (!digits.chars().allMatch(c -> c >= '0' && c <= '9')) {
            problems.add("barcode '" + text + "' is not all digits");
            return null;
        }
        return digits;
    }
    // endregion row

    private static String required(String raw, String field, List<String> problems) {
        String text = tidy(raw);
        if (text == null) {
            problems.add(field + " is missing");
        }
        return text;
    }

    // region group
    /** Cleans every row, then builds one product per style from the rows that passed. */
    public static Result clean(List<FeedRow> feed) {
        List<Rejection> rejections = new ArrayList<>();
        Map<String, Integer> skuLines = new HashMap<>();
        Map<String, Integer> barcodeLines = new HashMap<>();
        Map<String, List<CleanRow>> styles = new LinkedHashMap<>();
        for (FeedRow row : feed) {
            List<String> problems = new ArrayList<>();
            CleanRow clean = cleanRow(row, problems);
            if (clean != null) {
                Variant variant = clean.variant();
                Integer skuSeen = skuLines.get(variant.sku());
                Integer barcodeSeen = variant.barcode() == null ? null : barcodeLines.get(variant.barcode());
                if (skuSeen != null) {
                    problems.add("SKU " + variant.sku() + " is already on line " + skuSeen);
                }
                if (barcodeSeen != null) {
                    problems.add("barcode " + variant.barcode() + " is already on line " + barcodeSeen);
                }
            }
            if (!problems.isEmpty()) {
                rejections.add(new Rejection(List.of(row.line()), problems));
                continue;
            }
            skuLines.put(clean.variant().sku(), row.line());
            if (clean.variant().barcode() != null) {
                barcodeLines.put(clean.variant().barcode(), row.line());
            }
            styles.computeIfAbsent(clean.style().toUpperCase(Locale.ROOT), style -> new ArrayList<>()).add(clean);
        }
        List<Product> products = new ArrayList<>();
        styles.forEach((style, rows) -> {
            Product product = product(style, rows, rejections);
            if (product != null) {
                products.add(product);
            }
        });
        rejections.sort(Comparator.comparing(rejection -> rejection.lines().getFirst()));
        return new Result(List.copyOf(products), List.copyOf(rejections));
    }

    /**
     * All of a product or none of it: when its rows disagree, a person decides which row
     * is right.
     */
    private static Product product(String style, List<CleanRow> rows, List<Rejection> rejections) {
        List<String> problems = new ArrayList<>();
        agree(rows, "name", CleanRow::name, problems);
        agree(rows, "brand", CleanRow::brand, problems);
        agree(rows, "category", CleanRow::category, problems);
        if (problems.isEmpty()) {
            CleanRow first = rows.getFirst();
            try {
                return new Product(style, first.name(), first.brand(), first.category(), AXES.get(first.category()),
                        rows.stream().map(CleanRow::variant).toList());
            } catch (IllegalArgumentException invalid) {
                problems.add(invalid.getMessage());
            }
        }
        rejections.add(new Rejection(rows.stream().map(CleanRow::line).toList(), problems));
        return null;
    }
    // endregion group

    private static void agree(List<CleanRow> rows, String field, Function<CleanRow, String> value,
            List<String> problems) {
        Set<String> values = new LinkedHashSet<>();
        rows.forEach(row -> values.add(value.apply(row)));
        if (values.size() > 1) {
            problems.add("the rows disagree on " + field + ": " + String.join(" / ", values));
        }
    }
}
