package com.netanews.common;

import java.text.Normalizer;
import java.util.Locale;

/** Converts display names to safe partition values: "M. K. Stalin" → "m-k-stalin". */
public final class Slug {

    private Slug() {
    }

    public static String of(String name) {
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "");
        return normalized.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
    }
}
