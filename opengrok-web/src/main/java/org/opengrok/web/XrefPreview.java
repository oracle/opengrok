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
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.opengrok.indexer.util.IOUtils;
import org.opengrok.indexer.web.Prefix;
import org.opengrok.indexer.web.QueryParameters;
import org.opengrok.indexer.web.Util;

/**
 * A bounded plain-text view for large source files.
 */
public final class XrefPreview {

    private static final long MIN_FILE_SIZE = 1024 * 1024;
    static final int PAGE_SIZE = 1000;
    static final int MAX_LINE_LENGTH = 1024;
    private static final String LINE_PARAM = "line";
    private static final String FULL_PARAM = "full";

    private XrefPreview() {
    }

    public static boolean isEnabled(File file, HttpServletRequest request, PageConfig config) {
        return file.length() >= MIN_FILE_SIZE && !config.annotate()
                && !"true".equals(request.getParameter(FULL_PARAM));
    }

    public static void render(Writer out, InputStream source, HttpServletRequest request, PageConfig config)
            throws IOException {
        int start = config.getIntParam(LINE_PARAM, config.getIntParam(QueryParameters.FRAGMENT_IDENTIFIER_PARAM, 1));
        String context = request.getContextPath();
        String path = config.getUriEncodedPath();
        String revision = config.getRequestedRevision();
        var reader = new BufferedReader(IOUtils.createBOMStrippedReader(source, StandardCharsets.UTF_8.name()));
        write(out, readPage(reader, start), context + Prefix.XREF_P + path,
                context + Prefix.DOWNLOAD_P + path, revision, context + "/js/xref-preview-0.0.1.min.js");
    }

    static LinePage readPage(BufferedReader reader, int requestedLine) throws IOException {
        int start = Math.clamp(requestedLine, 1, Integer.MAX_VALUE - PAGE_SIZE);
        for (int skipped = 1; skipped < start; skipped++) {
            if (!readLine(reader, null)) {
                return new LinePage(start, List.of(), false, false);
            }
        }

        List<String> lines = new ArrayList<>(PAGE_SIZE);
        StringBuilder line = new StringBuilder();
        boolean truncated = false;
        while (lines.size() < PAGE_SIZE && readLine(reader, line)) {
            if (line.length() > MAX_LINE_LENGTH) {
                truncated = true;
                int end = MAX_LINE_LENGTH;
                if (Character.isHighSurrogate(line.charAt(end - 1))) {
                    end--;
                }
                line.setLength(end);
                line.append('\u2026');
            }
            lines.add(line.toString());
            line.setLength(0);
        }
        return new LinePage(start, lines, lines.size() == PAGE_SIZE && reader.read() != -1, truncated);
    }

    /**
     * Consume a line while limiting the amount of text retained, even for a file with very long lines.
     */
    private static boolean readLine(BufferedReader reader, StringBuilder line) throws IOException {
        int character = reader.read();
        if (character == -1) {
            return false;
        }
        while (character != -1 && character != '\n' && character != '\r') {
            if (line != null && line.length() <= MAX_LINE_LENGTH) {
                line.append((char) character);
            }
            character = reader.read();
        }
        if (character == '\r') {
            reader.mark(1);
            if (reader.read() != '\n') {
                reader.reset();
            }
        }
        return true;
    }

    static void write(Writer out, LinePage page, String path, String download, String revision, String script)
            throws IOException {
        String revisionQuery = revision.isEmpty() ? "" : QueryParameters.REVISION_PARAM_EQ
                + Util.uriEncode(revision);
        String xref = path + "?" + (revisionQuery.isEmpty() ? "" : revisionQuery + "&");
        int last = page.start() + page.lines().size() - 1;
        out.write("<nav id=\"xref-preview\" aria-label=\"Source preview\" data-first=\"" + page.start()
                + "\" data-last=\"" + last + "\">");
        if (page.lines().isEmpty()) {
            out.write("<p>No lines at or after line " + page.start() + ".</p>");
        } else {
            out.write("<p>Plain-text preview. Lines " + page.start() + "–" + last + ".");
            if (page.truncated()) {
                out.write(" Long lines are shortened.");
            }
            out.write("</p>");
        }

        if (page.start() > 1) {
            writeLink(out, xref + LINE_PARAM + "=" + Math.max(1, page.start() - PAGE_SIZE), "Previous lines");
        }
        if (page.hasMore()) {
            writeLink(out, xref + LINE_PARAM + "=" + (last + 1), "Next lines");
        }
        out.write("<form method=\"get\" action=\"" + Util.htmlize(path) + "\">");
        if (!revision.isEmpty()) {
            out.write("<input type=\"hidden\" name=\"" + QueryParameters.REVISION_PARAM + "\" value=\""
                    + Util.htmlize(revision) + "\">");
        }
        out.write("<label>Line <input type=\"number\" name=\"" + LINE_PARAM + "\" min=\"1\" required></label> "
                + "<button type=\"submit\">Go to line</button></form>");
        out.write("<a id=\"xref-full-view\" href=\"" + Util.htmlize(xref + FULL_PARAM + "=true#" + page.start())
                + "\">Full highlighted view</a> ");
        writeLink(out, revisionQuery.isEmpty() || PageConfig.DUMMY_REVISION.equals(revision)
                ? download : download + "?" + revisionQuery, "Download file");
        out.write("</nav><div id=\"src\"><pre>");
        int number = page.start();
        for (String line : page.lines()) {
            Util.readableLine(number++, out, null, null, null, null, true);
            out.write("<span>");
            Util.htmlize(line, out, true);
            out.write("</span>\n");
        }
        out.write("</pre></div><script src=\"" + Util.htmlize(script) + "\"></script>");
    }

    private static void writeLink(Writer out, String href, String label) throws IOException {
        out.write("<a href=\"" + Util.htmlize(href) + "\">" + label + "</a> ");
    }

    record LinePage(int start, List<String> lines, boolean hasMore, boolean truncated) {
    }
}
