package com.github.brane08.pdf.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Parses page-range specs into 0-based page indices, in the order given.
 *
 * <pre>
 *   7        single page (1-based)
 *   1-3      inclusive range; 5-1 runs backwards
 *   10-      page 10 to the last page
 *   -3       first page to page 3
 *   z        last page (z-1 = all pages reversed)
 *   odd      odd pages; even = even pages
 *   1-3,7,z  comma-separated items, concatenated
 * </pre>
 */
public final class PageRanges {

    private PageRanges() {}

    public static List<Integer> parse(String spec, int pageCount) {
        if (spec == null || spec.isBlank()) throw new IllegalArgumentException("Empty page range");
        if (pageCount < 1) throw new IllegalArgumentException("Document has no pages");
        List<Integer> out = new ArrayList<>();
        for (String raw : spec.split(",")) {
            String item = raw.trim().toLowerCase();
            if (item.isEmpty()) throw new IllegalArgumentException("Empty item in page range '" + spec + "'");
            switch (item) {
                case "odd" -> { for (int p = 1; p <= pageCount; p += 2) out.add(p - 1); }
                case "even" -> { for (int p = 2; p <= pageCount; p += 2) out.add(p - 1); }
                default -> addRange(item, pageCount, out);
            }
        }
        return out;
    }

    /** Pages NOT in {@code spec}, in document order. */
    public static List<Integer> complement(String spec, int pageCount) {
        Set<Integer> drop = new LinkedHashSet<>(parse(spec, pageCount));
        List<Integer> keep = new ArrayList<>();
        for (int i = 0; i < pageCount; i++) if (!drop.contains(i)) keep.add(i);
        return keep;
    }

    private static void addRange(String item, int pageCount, List<Integer> out) {
        int dash = item.indexOf('-');
        int from;
        int to;
        if (dash < 0) {
            from = to = page(item, pageCount);
        } else {
            String a = item.substring(0, dash).trim();
            String b = item.substring(dash + 1).trim();
            if (a.isEmpty() && b.isEmpty()) throw new IllegalArgumentException("Invalid page range '" + item + "'");
            from = a.isEmpty() ? 1 : page(a, pageCount);
            to = b.isEmpty() ? pageCount : page(b, pageCount);
        }
        int step = from <= to ? 1 : -1;
        for (int p = from; ; p += step) {
            out.add(p - 1);
            if (p == to) break;
        }
    }

    private static int page(String s, int pageCount) {
        if (s.equals("z")) return pageCount;
        int p;
        try {
            p = Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid page number '" + s + "'");
        }
        if (p < 1 || p > pageCount) {
            throw new IllegalArgumentException("Page " + p + " out of range 1-" + pageCount);
        }
        return p;
    }
}
