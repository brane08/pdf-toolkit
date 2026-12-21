package com.github.brane08.pdf.ui.pages;

import com.github.brane08.pdf.core.PdfOps;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageModelTest {

    private PageModel m;
    private int changes;

    @BeforeEach
    void setUp() {
        m = new PageModel();
        m.setOnChange(() -> changes++);
        m.load(6);
    }

    private PageModel.Page at(int i) {
        return m.pages().get(i);
    }

    /** Source pages, 1-based, with "r" + rotation when rotated: e.g. [1, 3r90]. */
    private List<String> state() {
        return m.pages().stream().map(p -> (p.source() + 1) + (p.rotation() == 0 ? "" : "r" + p.rotation())).toList();
    }

    private List<Integer> selectedSources() {
        return m.selection().stream().map(p -> p.source() + 1).toList();
    }

    @Test
    void clickToggleAndRangeSelection() {
        m.click(at(1), false, false);
        m.click(at(3), true, false);
        assertEquals(List.of(2, 4), selectedSources());
        m.click(at(5), false, true);                    // range from last clicked (4) to 6
        assertEquals(List.of(4, 5, 6), selectedSources());
        m.click(at(0), true, true);                     // ctrl+shift extends
        assertEquals(List.of(1, 2, 3, 4, 5, 6), selectedSources());
        m.click(at(2), false, false);
        assertEquals(List.of(3), selectedSources());
        m.click(at(2), true, false);
        assertEquals(List.of(), selectedSources());
    }

    @Test
    void moveBlockForwardAndBackward() {
        m.click(at(0), false, false);
        m.click(at(2), true, false);
        m.moveSelectedTo(5);                             // before page 6
        assertEquals(List.of("2", "4", "5", "1", "3", "6"), state());
        m.moveSelectedTo(0);
        assertEquals(List.of("1", "3", "2", "4", "5", "6"), state());
        m.moveSelectedTo(m.size());
        assertEquals(List.of("2", "4", "5", "6", "1", "3"), state());
        assertEquals(List.of(1, 3), selectedSources()); // selection follows the block
    }

    @Test
    void moveOntoItselfIsNotAnEdit() {
        m.click(at(2), false, false);
        m.moveSelectedTo(2);
        m.moveSelectedTo(3);
        assertFalse(m.canUndo());
        assertFalse(m.isModified());
    }

    @Test
    void rotateDeleteDuplicate() {
        m.click(at(1), false, false);
        m.rotateSelected(90);
        m.rotateSelected(-180);
        assertEquals("2r270", state().get(1));
        m.duplicateSelected();
        assertEquals(List.of("1", "2r270", "2r270", "3", "4", "5", "6"), state());
        assertEquals(1, m.selection().size());
        assertTrue(m.selection().get(0) == at(2));      // the copy is selected, not the original
        m.rotateSelected(90);
        assertEquals(List.of("1", "2r270", "2", "3", "4", "5", "6"), state());
        m.click(at(3), false, false);
        m.click(at(4), false, true);
        m.deleteSelected();
        assertEquals(List.of("1", "2r270", "2", "5", "6"), state());
        m.selectAll();
        assertThrows(IllegalStateException.class, m::deleteSelected);
    }

    @Test
    void undoRedo() {
        m.click(at(0), false, false);
        m.moveSelectedTo(m.size());
        m.rotateSelected(90);
        assertEquals(List.of("2", "3", "4", "5", "6", "1r90"), state());
        m.undo();
        assertEquals(List.of("2", "3", "4", "5", "6", "1"), state());
        m.undo();
        assertEquals(List.of("1", "2", "3", "4", "5", "6"), state());
        assertFalse(m.canUndo());
        m.redo();
        m.redo();
        assertEquals(List.of("2", "3", "4", "5", "6", "1r90"), state());
        m.undo();
        m.click(at(0), false, false);
        m.rotateSelected(180);                           // new edit clears redo
        assertFalse(m.canRedo());
    }

    @Test
    void editsForSave() {
        assertFalse(m.isModified());
        m.click(at(5), false, false);
        m.rotateSelected(90);
        m.moveSelectedTo(0);
        assertTrue(m.isModified());
        assertEquals(new PdfOps.PageEdit(5, 90), m.edits().get(0));
        assertEquals(new PdfOps.PageEdit(0, 0), m.edits().get(1));
        assertEquals(6, m.edits().size());
        assertTrue(changes > 0);
    }

    @Test
    void deletingOnlyTrailingPagesIsAModification() {
        PageModel m = new PageModel();
        m.load(3);
        m.click(m.pages().get(2), false, false);
        m.deleteSelected();
        assertTrue(m.isModified());
        m.undo();
        assertFalse(m.isModified());
    }
}
