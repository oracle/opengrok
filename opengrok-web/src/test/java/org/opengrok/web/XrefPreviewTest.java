/*
 * CDDL HEADER START
 *
 * The contents of this file are subject to the terms of the
 * Common Development and Distribution License (the "License").
 * You may not use this file except in compliance with the License.
 *
 * See LICENSE.txt included in this distribution for the specific
 * language governing permissions and limitations under the License.
 *
 * When distributing Covered Code, include this CDDL HEADER in each
 * file and include the License file at LICENSE.txt.
 * If applicable, add the following below this CDDL HEADER, with the
 * fields enclosed by brackets "[]" replaced with your own identifying
 * information: Portions Copyright [yyyy] [name of copyright owner]
 *
 * CDDL HEADER END
 */

/*
 * Copyright (c) 2026, OpenGrok contributors.
 */
package org.opengrok.web;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XrefPreviewTest {

    private static XrefPreview.LinePage read(String text, int line) throws IOException {
        try (var reader = new BufferedReader(new StringReader(text))) {
            return XrefPreview.readPage(reader, line);
        }
    }

    @Test
    void shouldReadOnlyRequestedRange() throws IOException {
        var page = read("before\r\n" + "in range\n".repeat(XrefPreview.PAGE_SIZE) + "next page", 2);

        assertEquals(2, page.start());
        assertEquals(XrefPreview.PAGE_SIZE, page.lines().size());
        assertEquals("in range", page.lines().getLast());
        assertTrue(page.hasMore());
    }

    @Test
    void shouldHandleMixedLineEndingsAndEndOfFile() throws IOException {
        var page = read("one\r\ntwo\rthree\nfour", 2);
        assertEquals(List.of("two", "three", "four"), page.lines());
        assertFalse(page.hasMore());
        assertTrue(read("only one line", 2).lines().isEmpty());
        assertFalse(read("last line\n".repeat(XrefPreview.PAGE_SIZE), 1).hasMore());
    }

    @Test
    void shouldBoundLongLinesWithoutSplittingSurrogatePairs() throws IOException {
        String prefix = "x".repeat(XrefPreview.MAX_LINE_LENGTH - 1);
        var page = read(prefix + "\uD83D\uDE00" + "y".repeat(10000) + "\nnext", 1);

        assertEquals(List.of(prefix + "\u2026", "next"), page.lines());
        assertTrue(page.truncated());
    }

    @Test
    void shouldEscapeSourceAndPreserveLineAndRevisionLinks() throws IOException {
        StringWriter html = new StringWriter();
        XrefPreview.write(html, new XrefPreview.LinePage(50000, List.of("<tag>"), true, false),
                "/source/xref/a%20b.xml", "/source/download/a%20b.xml", "abcd", "/preview.js");
        String markup = html.toString();

        assertTrue(markup.contains("name=\"50000\" href=\"#50000\""));
        assertTrue(markup.contains("&lt;tag&gt;"));
        assertTrue(markup.contains("r=abcd&amp;line=49000"));
        assertTrue(markup.contains("r=abcd&amp;line=50001"));
        assertTrue(markup.contains("r=abcd&amp;full=true#50000"));
        assertTrue(markup.contains("/source/download/a%20b.xml?r=abcd"));
    }

    @Test
    void shouldDownloadWorkingFileForUnknownRevision() throws IOException {
        StringWriter html = new StringWriter();
        XrefPreview.write(html, new XrefPreview.LinePage(1, List.of("first"), false, false),
                "/source/xref/file.xml", "/source/download/file.xml", PageConfig.DUMMY_REVISION, "/preview.js");

        assertTrue(html.toString().contains("href=\"/source/download/file.xml\">Download file"));
        assertFalse(html.toString().contains("Next lines"));
    }
}
