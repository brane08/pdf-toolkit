package com.github.brane08.pdf.core;

import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * COS-level outline (bookmark) tree editing. PDFBox's API can append items but not remove or
 * move them, so children are relinked directly and open counts recomputed afterwards.
 */
final class Outlines {

    private Outlines() {}

    /** Direct children, in order. Guards against cyclic sibling links in broken files. */
    static List<COSDictionary> children(COSDictionary node) {
        List<COSDictionary> out = new ArrayList<>();
        Set<COSDictionary> seen = PageReorder.identitySet();
        COSDictionary c = node.getCOSDictionary(COSName.FIRST);
        while (c != null && seen.add(c)) {
            out.add(c);
            c = c.getCOSDictionary(COSName.NEXT);
        }
        return out;
    }

    /** Makes {@code kids} the children of {@code node}, in order. Counts are left to {@link #fixCounts}. */
    static void setChildren(COSDictionary node, List<COSDictionary> kids) {
        node.removeItem(COSName.FIRST);
        node.removeItem(COSName.LAST);
        COSDictionary prev = null;
        for (COSDictionary k : kids) {
            k.setItem(COSName.PARENT, node);
            k.removeItem(COSName.NEXT);
            if (prev == null) {
                k.removeItem(COSName.PREV);
                node.setItem(COSName.FIRST, k);
            } else {
                k.setItem(COSName.PREV, prev);
                prev.setItem(COSName.NEXT, k);
            }
            prev = k;
        }
        if (prev != null) node.setItem(COSName.LAST, prev);
    }

    /**
     * Recomputes /Count below {@code node}, keeping each item's open/closed state (the sign of
     * its current count). Returns the number of descendants visible when {@code node} is open.
     */
    static int fixCounts(COSDictionary node, boolean isRoot) {
        boolean open = isRoot || node.getInt(COSName.COUNT, 0) > 0;
        int visible = 0;
        for (COSDictionary k : children(node)) {
            int kidVisible = fixCounts(k, false);
            visible += 1 + (k.getInt(COSName.COUNT, 0) > 0 ? kidVisible : 0);
        }
        if (visible == 0) node.removeItem(COSName.COUNT);
        else node.setInt(COSName.COUNT, open ? visible : -visible);
        return visible;
    }
}
