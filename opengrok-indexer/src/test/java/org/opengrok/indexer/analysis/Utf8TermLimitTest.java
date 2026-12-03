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

import java.io.IOException;
import java.io.StringReader;
import java.util.stream.Stream;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.core.KeywordAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.analysis.tokenattributes.OffsetAttribute;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.util.UnicodeUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.opengrok.indexer.analysis.plain.DefinitionsTokenStream;
import org.opengrok.indexer.analysis.plain.PlainFullTokenizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises Lucene's byte limit at both OpenGrok token producers.
 */
class Utf8TermLimitTest {
    private static final int SOURCE_START = 7;

    static Stream<Arguments> terms() {
        return Stream.of(
                Arguments.of("empty", "", ""),
                Arguments.of("ordinary", "ordinary_identifier", "ordinary_identifier"),
                Arguments.of("ASCII at limit", "a".repeat(32766), "a".repeat(32766)),
                Arguments.of("ASCII over limit", "a".repeat(40000), "a".repeat(32766)),
                Arguments.of("two-byte at limit", "\u00e9".repeat(16383), "\u00e9".repeat(16383)),
                Arguments.of("two-byte over limit", "\u00e9".repeat(16384), "\u00e9".repeat(16383)),
                Arguments.of("three-byte at limit", "\u4e2d".repeat(10922), "\u4e2d".repeat(10922)),
                Arguments.of("three-byte over limit", "\u4e2d".repeat(13060), "\u4e2d".repeat(10922)),
                Arguments.of("supplementary", "\ud83d\ude00".repeat(8192), "\ud83d\ude00".repeat(8191)),
                Arguments.of("pair fits", "a".repeat(32762) + "\ud83d\ude00",
                        "a".repeat(32762) + "\ud83d\ude00"),
                Arguments.of("pair crosses limit", "a".repeat(32763) + "\ud83d\ude00", "a".repeat(32763)),
                Arguments.of("unpaired high fits", "a".repeat(32763) + "\ud800", "a".repeat(32763) + "\ud800"),
                Arguments.of("unpaired low fits", "a".repeat(32763) + "\udc00", "a".repeat(32763) + "\udc00"),
                Arguments.of("unpaired high over limit", "a".repeat(32764) + "\ud800", "a".repeat(32764)),
                Arguments.of("unpaired low over limit", "a".repeat(32764) + "\udc00", "a".repeat(32764)));
    }

    @ParameterizedTest(name = "full: {0}")
    @MethodSource("terms")
    void fullTextTermsRespectByteLimit(String description, String input, String expected) throws IOException {
        try (JFlexTokenizer tokens = new JFlexTokenizer(new PlainFullTokenizer(new StringReader("")))) {
            tokens.setAttribs(input, SOURCE_START, SOURCE_START + input.length());
            assertTerm(tokens, input, expected, description);
        }
    }

    @ParameterizedTest(name = "defs: {0}")
    @MethodSource("terms")
    void definitionTermsRespectByteLimit(String description, String input, String expected) throws IOException {
        try (DefinitionsTokenStream tokens = definitions(input)) {
            assertTrue(tokens.incrementToken());
            assertTerm(tokens, input, expected, description);
            assertFalse(tokens.incrementToken());
        }
    }

    private static void assertTerm(TokenStream tokens, String input, String expected, String description) {
        String actual = tokens.getAttribute(CharTermAttribute.class).toString();
        assertEquals(expected.length(), actual.length(), description + " prefix length");
        assertTrue(expected.equals(actual), description + " prefix contents");
        assertTrue(UnicodeUtil.calcUTF16toUTF8Length(actual, 0, actual.length()) <= IndexWriter.MAX_TERM_LENGTH);
        OffsetAttribute offsets = tokens.getAttribute(OffsetAttribute.class);
        assertEquals(SOURCE_START, offsets.startOffset());
        assertEquals(SOURCE_START + input.length(), offsets.endOffset());
    }

    private static DefinitionsTokenStream definitions(String symbol) throws IOException {
        String source = " ".repeat(SOURCE_START) + symbol + "()\n";
        Definitions defs = new Definitions();
        defs.addTag(1, symbol, "function", source, SOURCE_START, SOURCE_START + symbol.length());
        DefinitionsTokenStream tokens = new DefinitionsTokenStream();
        tokens.initialize(defs, StreamSource.fromString(source), null);
        return tokens;
    }

    @Test
    void fullTextDocumentWithMultibyteTermRemainsSearchable() throws IOException {
        try (ByteBuffersDirectory directory = new ByteBuffersDirectory();
             Analyzer analyzer = new Analyzer() {
                 @Override
                 protected TokenStreamComponents createComponents(String fieldName) {
                     return new TokenStreamComponents(new JFlexTokenizer(new PlainFullTokenizer(new StringReader(""))));
                 }
             };
             IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(analyzer))) {
            Document document = new Document();
            document.add(new TextField("full", "\u4e2d".repeat(13060) + " sentinel", TextField.Store.NO));
            writer.addDocument(document);
            writer.commit();
            try (DirectoryReader reader = DirectoryReader.open(directory)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                assertEquals(1, reader.numDocs());
                assertEquals(1, searcher.count(new TermQuery(new Term("full", "sentinel"))));
                assertEquals(1, searcher.count(new TermQuery(new Term("full", "\u4e2d".repeat(10922)))));
            }
        }
    }

    @Test
    void documentWithLongDefinitionRemainsSearchable() throws IOException {
        try (ByteBuffersDirectory directory = new ByteBuffersDirectory();
             Analyzer analyzer = new KeywordAnalyzer();
             IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(analyzer));
             DefinitionsTokenStream tokens = definitions("a".repeat(40000))) {
            Document document = new Document();
            document.add(new TextField("defs", tokens));
            writer.addDocument(document);
            writer.commit();
            try (DirectoryReader reader = DirectoryReader.open(directory)) {
                assertEquals(1, reader.numDocs());
                assertEquals(1, new IndexSearcher(reader).count(new TermQuery(new Term("defs", "a".repeat(32766)))));
            }
        }
    }
}
