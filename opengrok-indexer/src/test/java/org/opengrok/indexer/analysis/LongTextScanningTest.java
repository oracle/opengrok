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
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.analysis.tokenattributes.OffsetAttribute;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.opengrok.indexer.analysis.c.CxxXref;
import org.opengrok.indexer.analysis.javascript.JavaScriptSymbolTokenizer;
import org.opengrok.indexer.analysis.javascript.JavaScriptXref;
import org.opengrok.indexer.analysis.plain.PlainXref;
import org.opengrok.indexer.analysis.plain.XMLXref;
import org.opengrok.indexer.analysis.rust.RustXref;
import org.opengrok.indexer.analysis.typescript.TypeScriptSymbolTokenizer;
import org.opengrok.indexer.analysis.typescript.TypeScriptXref;
import org.opengrok.indexer.util.StreamUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/**
 * Prevents single-character fallback while looking for nonexistent paths or URIs.
 */
class LongTextScanningTest {
    private static final String WORD = "ordinary_word_123".repeat(2048);

    /** A scanner and a lexical context that treats the payload as plain text. */
    record ScanCase(String name, Function<Reader, JFlexSymbolMatcher> scanner, String before, String after) {
        @Override
        public String toString() {
            return name;
        }
    }

    static Stream<ScanCase> wordContexts() {
        return Stream.concat(Stream.of(
                new ScanCase("XML text", XMLXref::new, "<x>", "</x>"),
                new ScanCase("XML comment", XMLXref::new, "<!--", "-->"),
                new ScanCase("XML CDATA", XMLXref::new, "<![CDATA[", "]]>"),
                new ScanCase("XML double quote", XMLXref::new, "<x a=\"", "\"/>"),
                new ScanCase("XML single quote", XMLXref::new, "<x a='", "'/>"),
                new ScanCase("C++ string", CxxXref::new, "\"", "\";"),
                new ScanCase("C++ character", CxxXref::new, "'", "';"),
                new ScanCase("C++ comment", CxxXref::new, "/*", "*/"),
                new ScanCase("C++ line comment", CxxXref::new, "//", "\n"),
                new ScanCase("Rust string", RustXref::new, "b\"", "\";"),
                new ScanCase("Rust raw string", RustXref::new, "r##\"", "\"##;"),
                new ScanCase("Rust comment", RustXref::new, "/*outer /*", "*/ outer*/"),
                new ScanCase("Rust line comment", RustXref::new, "//", "\n")),
                Stream.of(
                        scriptContexts("JavaScript xref", JavaScriptXref::new),
                        scriptContexts("TypeScript xref", TypeScriptXref::new),
                        scriptContexts("JavaScript symbols", JavaScriptSymbolTokenizer::new),
                        scriptContexts("TypeScript symbols", TypeScriptSymbolTokenizer::new))
                        .flatMap(Function.identity()));
    }

    private static Stream<ScanCase> scriptContexts(String name, Function<Reader, JFlexSymbolMatcher> scanner) {
        return Stream.of(
                new ScanCase(name + " string", scanner, "\"", "\";"),
                new ScanCase(name + " single quote", scanner, "'", "';"),
                new ScanCase(name + " template", scanner, "`", "`;"),
                new ScanCase(name + " comment", scanner, "/*", "*/"),
                new ScanCase(name + " line comment", scanner, "//", "\n"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("wordContexts")
    void consumesOrdinaryRunWithoutSingleCharacterFallback(ScanCase sample) throws IOException {
        assertSingleTextRun(sample, WORD);
    }

    @Test
    void consumesIndentationWithoutRepeatedEndOfLineLookahead() throws IOException {
        assertSingleTextRun(new ScanCase("plain indentation", PlainXref::new, "", "leaf\n"),
                " \t\f".repeat(8192));
    }

    private static void assertSingleTextRun(ScanCase sample, String text) throws IOException {
        try (StringReader reader = new StringReader(sample.before() + text + sample.after())) {
            JFlexSymbolMatcher matcher = sample.scanner().apply(reader);
            NonSymbolMatchedListener listener = mock(NonSymbolMatchedListener.class);
            AtomicInteger matched = new AtomicInteger();
            doAnswer(call -> {
                TextMatchedEvent event = call.getArgument(0);
                if (event.getStart() == sample.before().length()) {
                    // Fail at the first fallback, rather than timing a quadratic scan to completion.
                    assertEquals(text.length(), event.getStr().length(), "plain run must be consumed as a unit");
                    assertTrue(text.equals(event.getStr()));
                    assertEquals(sample.before().length() + text.length(), event.getEnd());
                    matched.incrementAndGet();
                }
                return null;
            }).when(listener).nonSymbolMatched(any());
            matcher.setNonSymbolMatchedListener(listener);
            int token;
            do {
                token = matcher.yylex();
            } while (token != matcher.getYYEOF());
            assertEquals(1, matched.get(), "ordinary run must be emitted exactly once");
        }
    }

    static Stream<Arguments> renderers() {
        return Stream.of(
                Arguments.of("xml", (Function<Reader, JFlexSymbolMatcher>) XMLXref::new),
                Arguments.of("cxx", (Function<Reader, JFlexSymbolMatcher>) CxxXref::new),
                Arguments.of("rust", (Function<Reader, JFlexSymbolMatcher>) RustXref::new),
                Arguments.of("javascript", (Function<Reader, JFlexSymbolMatcher>) JavaScriptXref::new),
                Arguments.of("typescript", (Function<Reader, JFlexSymbolMatcher>) TypeScriptXref::new),
                Arguments.of("plain", (Function<Reader, JFlexSymbolMatcher>) PlainXref::new));
    }

    @ParameterizedTest(name = "links and formatting: {0}")
    @MethodSource("renderers")
    void preservesLinksAndFormatting(String name, Function<Reader, JFlexSymbolMatcher> scanner) throws IOException {
        try (Reader input = StreamUtils.readerFromResource("analysis/longtext/" + name + ".txt");
             Reader expected = StreamUtils.readerFromResource("analysis/longtext/" + name + "_xref.html")) {
            StringWriter output = new StringWriter();
            new JFlexXref(scanner.apply(input)).write(output);
            assertEquals(StreamUtils.readToEnd(expected), output.toString());
        }
    }

    static Stream<ScanCase> symbolContexts() {
        return Stream.concat(scriptContexts("JavaScript", JavaScriptSymbolTokenizer::new),
                scriptContexts("TypeScript", TypeScriptSymbolTokenizer::new));
    }

    @ParameterizedTest(name = "symbols and offsets: {0}")
    @MethodSource("symbolContexts")
    void preservesSymbolsAfterLongCommentsAndStrings(ScanCase sample) throws IOException {
        String input = sample.before() + WORD + sample.after() + "\nconst marker = outside;\n";
        try (JFlexTokenizer tokens = new JFlexTokenizer(sample.scanner().apply(new StringReader("")))) {
            tokens.setReader(new StringReader(input));
            tokens.reset();
            int count = 0;
            List<String> expected = List.of("marker", "outside");
            while (tokens.incrementToken()) {
                assertTrue(count < expected.size(), "comment/string must not be indexed as an identifier");
                String symbol = expected.get(count++);
                assertEquals(symbol, tokens.getAttribute(CharTermAttribute.class).toString());
                OffsetAttribute offsets = tokens.getAttribute(OffsetAttribute.class);
                assertEquals(input.indexOf(symbol), offsets.startOffset());
                assertEquals(input.indexOf(symbol) + symbol.length(), offsets.endOffset());
            }
            tokens.end();
            assertEquals(expected.size(), count);
        }
    }
}
