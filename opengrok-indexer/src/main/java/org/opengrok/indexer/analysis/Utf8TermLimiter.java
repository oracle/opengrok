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
package org.opengrok.indexer.analysis;

import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.util.UnicodeUtil;

/** Enforces Lucene's byte limit at the full-text and definition token boundaries. */
public final class Utf8TermLimiter {
    private Utf8TermLimiter() {
    }

    /**
     * Returns the longest whole-code-point prefix allowed in a Lucene term.
     * Unpaired surrogates use Lucene's three-byte replacement encoding.
     *
     * @param value non-null token text
     * @return the original string or its prefix within the UTF-8 byte limit
     */
    public static String truncate(String value) {
        if (value.length() <= IndexWriter.MAX_TERM_LENGTH / UnicodeUtil.MAX_UTF8_BYTES_PER_CHAR) {
            return value;
        }
        int end = 0;
        int bytes = 0;
        while (end < value.length()) {
            char current = value.charAt(end);
            boolean pair = Character.isHighSurrogate(current) && end + 1 < value.length()
                    && Character.isLowSurrogate(value.charAt(end + 1));
            // Lucene encodes unpaired surrogates as the three-byte replacement character.
            int width = pair ? 4 : current < 0x80 ? 1 : current < 0x800 ? 2 : 3;
            if (bytes + width > IndexWriter.MAX_TERM_LENGTH) {
                break;
            }
            bytes += width;
            end += pair ? 2 : 1;
        }
        return end == value.length() ? value : value.substring(0, end);
    }
}
