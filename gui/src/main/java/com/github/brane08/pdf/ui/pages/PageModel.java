package com.github.brane08.pdf.ui.pages;

import com.github.brane08.pdf.core.PdfOps;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Editable page list for the Organize tab: order, extra rotation and selection, with undo.
 * No JavaFX dependency, so it is unit-testable; the view listens via {@link #setOnChange}.
 */
public final class PageModel {

    /** One page in the edited document. Identity matters: duplicates are distinct pages. */
    public static final class Page {
        private final int source;
        private int rotation;

        Page(int source, int rotation) {
            this.source = source;
            this.rotation = rotation;
        }

        /** 0-based page index in the source document. */
        public int source() {
            return source;
        }

        /** Extra clockwise rotation, 0/90/180/270. */
        public int rotation() {
            return rotation;
        }

        Page copy() {
            return new Page(source, rotation);
        }
    }

    private static final int UNDO_LIMIT = 100;

    private List<Page> pages = new ArrayList<>();
    private final Set<Page> selected = Collections.newSetFromMap(new IdentityHashMap<>());
    private Page anchor;
    private final Deque<List<Page>> undo = new ArrayDeque<>();
    private final Deque<List<Page>> redo = new ArrayDeque<>();
    private Runnable onChange = () -> {};

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Page count of the source document. */
    private int loaded;

    /** Starts over with {@code count} pages in source order. */
    public void load(int count) {
        loaded = count;
        pages = new ArrayList<>();
        for (int i = 0; i < count; i++) pages.add(new Page(i, 0));
        selected.clear();
        anchor = null;
        undo.clear();
        redo.clear();
        onChange.run();
    }

    public List<Page> pages() {
        return Collections.unmodifiableList(pages);
    }

    public int size() {
        return pages.size();
    }

    // ---- selection -------------------------------------------------------------------------

    public boolean isSelected(Page p) {
        return selected.contains(p);
    }

    /** Selected pages in document order. */
    public List<Page> selection() {
        return pages.stream().filter(selected::contains).toList();
    }

    /**
     * Click semantics of file managers: plain click selects only {@code p}; {@code toggle}
     * (Ctrl/Cmd) adds or removes it; {@code range} (Shift) selects from the last clicked page.
     */
    public void click(Page p, boolean toggle, boolean range) {
        if (range && anchor != null && pages.contains(anchor)) {
            int a = pages.indexOf(anchor);
            int b = pages.indexOf(p);
            if (!toggle) selected.clear();
            for (int i = Math.min(a, b); i <= Math.max(a, b); i++) selected.add(pages.get(i));
        } else if (toggle) {
            if (!selected.remove(p)) selected.add(p);
            anchor = p;
        } else {
            selected.clear();
            selected.add(p);
            anchor = p;
        }
        onChange.run();
    }

    /** Selects {@code p} unless it already is (used before dragging an unselected page). */
    public void ensureSelected(Page p) {
        if (!selected.contains(p)) click(p, false, false);
    }

    public void selectAll() {
        selected.addAll(pages);
        onChange.run();
    }

    public void clearSelection() {
        selected.clear();
        onChange.run();
    }

    // ---- edits -------------------------------------------------------------------------------

    /** Rotates the selection clockwise by {@code degrees} (multiple of 90, may be negative). */
    public void rotateSelected(int degrees) {
        if (selected.isEmpty()) return;
        snapshot();
        for (Page p : selected) p.rotation = Math.floorMod(p.rotation + degrees, 360);
        onChange.run();
    }

    public void deleteSelected() {
        if (selected.isEmpty()) return;
        if (selected.size() == pages.size()) throw new IllegalStateException("A document needs at least one page");
        snapshot();
        pages.removeIf(selected::contains);
        selected.clear();
        anchor = null;
        onChange.run();
    }

    /** Inserts a copy right after each selected page; the copies become the selection. */
    public void duplicateSelected() {
        if (selected.isEmpty()) return;
        snapshot();
        List<Page> out = new ArrayList<>();
        List<Page> copies = new ArrayList<>();
        for (Page p : pages) {
            out.add(p);
            if (selected.contains(p)) {
                Page c = p.copy();
                out.add(c);
                copies.add(c);
            }
        }
        pages = out;
        selected.clear();
        selected.addAll(copies);
        onChange.run();
    }

    /**
     * Moves the selection, as a block in its current order, to just before the page now at
     * {@code index} ({@code size()} = the end).
     */
    public void moveSelectedTo(int index) {
        if (selected.isEmpty()) return;
        index = Math.max(0, Math.min(index, pages.size()));
        List<Page> block = selection();
        int before = 0;
        for (int i = 0; i < index; i++) if (selected.contains(pages.get(i))) before++;
        List<Page> rest = new ArrayList<>(pages);
        rest.removeIf(selected::contains);
        rest.addAll(index - before, block);
        if (sameOrder(rest, pages)) return;
        snapshot();
        pages = rest;
        onChange.run();
    }

    private static boolean sameOrder(List<Page> a, List<Page> b) {
        for (int i = 0; i < a.size(); i++) if (a.get(i) != b.get(i)) return false;
        return true;
    }

    // ---- undo --------------------------------------------------------------------------------

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    public void undo() {
        if (undo.isEmpty()) return;
        redo.push(copyOf(pages));
        restore(undo.pop());
    }

    public void redo() {
        if (redo.isEmpty()) return;
        undo.push(copyOf(pages));
        restore(redo.pop());
    }

    private void snapshot() {
        undo.push(copyOf(pages));
        if (undo.size() > UNDO_LIMIT) undo.removeLast();
        redo.clear();
    }

    private void restore(List<Page> state) {
        pages = copyOf(state);
        selected.clear();
        anchor = null;
        onChange.run();
    }

    private static List<Page> copyOf(List<Page> list) {
        List<Page> out = new ArrayList<>(list.size());
        for (Page p : list) out.add(p.copy());
        return out;
    }

    // ---- result ------------------------------------------------------------------------------

    /** True if saving would change the document. */
    public boolean isModified() {
        if (pages.size() != loaded) return true;
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i);
            if (p.source != i || p.rotation != 0) return true;
        }
        return false;
    }

    public List<PdfOps.PageEdit> edits() {
        return pages.stream().map(p -> new PdfOps.PageEdit(p.source, p.rotation)).toList();
    }
}
