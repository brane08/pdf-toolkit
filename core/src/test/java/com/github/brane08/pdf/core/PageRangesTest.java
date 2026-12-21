package com.github.brane08.pdf.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageRangesTest {

    @Test
    void singlesAndRanges() {
        assertEquals(List.of(0, 1, 2, 6), PageRanges.parse("1-3,7", 10));
        assertEquals(List.of(7, 8, 9), PageRanges.parse("8-", 10));
        assertEquals(List.of(0, 1), PageRanges.parse("-2", 10));
        assertEquals(List.of(4, 3, 2), PageRanges.parse("5-3", 10));
    }

    @Test
    void keywords() {
        assertEquals(List.of(4), PageRanges.parse("z", 5));
        assertEquals(List.of(4, 3, 2, 1, 0), PageRanges.parse("z-1", 5));
        assertEquals(List.of(0, 2, 4), PageRanges.parse("odd", 5));
        assertEquals(List.of(1, 3), PageRanges.parse(" EVEN ", 5));
    }

    @Test
    void complementKeepsDocumentOrder() {
        assertEquals(List.of(0, 2, 4), PageRanges.complement("4,2", 5));
    }

    @Test
    void rejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () -> PageRanges.parse("", 5));
        assertThrows(IllegalArgumentException.class, () -> PageRanges.parse("6", 5));
        assertThrows(IllegalArgumentException.class, () -> PageRanges.parse("0", 5));
        assertThrows(IllegalArgumentException.class, () -> PageRanges.parse("1,,2", 5));
        assertThrows(IllegalArgumentException.class, () -> PageRanges.parse("a-b", 5));
        assertThrows(IllegalArgumentException.class, () -> PageRanges.parse("-", 5));
    }
}
