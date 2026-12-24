package dev.commercepath.commerce.catalogue;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * A product as customers think of it, such as the Trail Runner 2, with the variants the shop actually sells. Price
 * and stock are not here: they belong to each variant's SKU and live in their own services.
 */
public record Product(String code, String name, String brand, String category, Set<Axis> axes,
        List<Variant> variants) {

    // region model
    /** The ways variants of one product differ. A product uses one or both. */
    public enum Axis { SIZE, COLOUR }

    /**
     * One thing the shop can sell and count: a SKU, such as the Trail Runner 2 in black,
     * UK 9.
     */
    public record Variant(String sku, String size, String colour, String barcode) {

        public Variant {
            // "tr2-blk-9" and "TR2-BLK-9" are one SKU
            sku = sku.strip().toUpperCase(Locale.ROOT);
        }

        String valueOf(Axis axis) {
            return axis == Axis.SIZE ? size : colour;
        }
    }

    public Product {
        Objects.requireNonNull(name);
        Objects.requireNonNull(brand);
        Objects.requireNonNull(category);
        code = code.strip().toUpperCase(Locale.ROOT);
        EnumSet<Axis> ordered = EnumSet.noneOf(Axis.class);
        ordered.addAll(axes);
        axes = Collections.unmodifiableSet(ordered);
        variants = List.copyOf(variants);
        if (variants.isEmpty()) {
            throw new IllegalArgumentException(code + " has no variants");
        }
        Set<String> skus = new HashSet<>();
        Set<List<String>> combinations = new HashSet<>();
        for (Variant v : variants) {
            for (Axis axis : Axis.values()) {
                if (axes.contains(axis) != (v.valueOf(axis) != null)) {
                    String rule = axes.contains(axis) ? " has no " : " must not have a ";
                    throw new IllegalArgumentException(v.sku() + rule + axis.name().toLowerCase(Locale.ROOT)
                            + ", because " + code + " varies by " + axes);
                }
            }
            if (!skus.add(v.sku())) {
                throw new IllegalArgumentException(code + " lists SKU " + v.sku() + " twice");
            }
            // A list allows nulls, so a product with no colour gets one entry per size.
            if (!combinations.add(Arrays.asList(v.size(), v.colour()))) {
                throw new IllegalArgumentException(code + " has two variants in size " + v.size() + ", colour "
                        + v.colour());
            }
        }
    }
    // endregion model
}
