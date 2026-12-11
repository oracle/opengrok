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
 * Copyright (c) 2017, 2021, Oracle and/or its affiliates. All rights reserved.
 * Portions Copyright (c) 2018, Chris Fraire <cfraire@me.com>.
 */
package org.opengrok.indexer.history;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.opengrok.indexer.configuration.CommandTimeoutType;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 *
 * @author Krystof Tulinger
 */
class RepositoryTest {

    @Test
    void testMultipleDateFormats() throws ParseException {
        String[][] tests = new String[][]{
            {"2016-01-01 10:00:00", "'abcd'", "yyyy", "yyyy-MM-dd HH:mm:ss"},
            {"2016 Sat, 5 Apr 2008 15:12:51 +0000", "yyyy d MMM yyyy HH:mm:ss Z", "yyyy EE, d MMM yyyy HH:mm:ss Z"},
            {"Sat, 5 Apr 2008 15:12:51 +0000", "d MMM yyyy Z", "EE, d MMM yyyy HH:mm:ss Z"},
            {"2016_01_01T10:00:00Z", "yyyy_MM_dd'T'HH:mm:ss'Z'"},
            {"2016-01-01 10:00", "yyyy-MM-dd", "yyyy-MM-dd HH", "yyyy-MM-dd HH:mm"},
            {"2016_01_01 10:00 +0000", "yyyy_MM_dd HH:mm Z"},
            {"2016-01-01 10:00:00 +0000", "yyyy-MM-dd HH:mm:ss Z", "'bad format'"},
            {"2016-01-01 10:00 +0000", "y-MM-d HH:mm", "yyyy-MM-dd HH:mm Z"},
            {"2016-01-02 10:00 +0000", "yyyy-MM HH:mm Z", "yyyy-MM-dd HH:mm Z"}
        };

        for (String[] test : tests) {
            RepositoryImplementation repository = new RepositoryImplementation();
            repository.setDatePatterns(Arrays.copyOfRange(test, 1, test.length));
            assertDoesNotThrow( () -> repository.parse(test[0]));
        }
    }

    @Test
    void testDateFormats() throws ParseException {
        String[][] tests = new String[][]{
            {"2016-01-01 10:00:00", "yyyy-MM-dd HH:mm:ss"},
            {"2016 Sat, 5 Apr 2008 15:12:51 +0000", "yyyy EE, d MMM yyyy HH:mm:ss Z"},
            {"Sat, 5 Apr 2008 15:12:51 +0000", "EE, d MMM yyyy HH:mm:ss Z"},
            {"2016_01_01T10:00:00Z", "yyyy_MM_dd'T'HH:mm:ss'Z'"},
            {"2016-01-01 10:00", "yyyy-MM-dd HH:mm"},
            {"2016_01_01 10:00 +0000", "yyyy_MM_dd HH:mm Z"},
            {"2016-01-01 10:00:00 +0000", "yyyy-MM-dd HH:mm:ss Z"},
            {"2016-01-01 10:00 +0000", "yyyy-MM-dd HH:mm Z"},
            {"2016-01-02 10:00 +0000", "yyyy-MM-dd HH:mm Z"},
            {"2017-01-01 10:00 +0700", "yyyy-MM-dd HH:mm Z"},
            {"2016-12-31 10:00 +0000", "yyyy-MM-dd HH:mm Z"}
        };

        for (String[] test : tests) {
            RepositoryImplementation repository = new RepositoryImplementation();
            repository.setDatePatterns(new String[]{test[1]});
            assertDoesNotThrow( () -> repository.parse(test[0]));
        }
    }

    /**
     * Test if the repository will correctly throw an exception when no date
     * format is specified.
     */
    @Test
    void testDateFormatsNoFormat() {
        String[] tests = new String[]{
            "abcd",
            "2016-01-01 10:00:00",
            "2016 Sat, 1 Apr 2008 15:12:51 +0000",
            "Sat, 1 Dub 2008 15:12:51 +0000",
            "2016_01_01T10:00:00Z",
            "2016-01-01 10:00",
            "2016_01_01 10:00 +0000",
            "2016-01-01 10:00:00 +0000",
            "2016-01-01 10:00 +0000",
            "2016-01-02 10:00 +0000",
            "2017-01-01 10:00 +0700",
            "2016-12-31 10:00 +0000"
        };

        RepositoryImplementation repository = new RepositoryImplementation();
        repository.setDatePatterns(new String[0]);

        for (String test : tests) {
            assertThrows(ParseException.class, () -> repository.parse(test));
        }
    }

    @Test
    void testMultipleInvalidDateFormats() {
        String[][] tests = new String[][]{
            {"2016-01-01 10:00:00", "'abcd'", "MMM yy:ss ", "EE, d MMM yyyy Hss Z"},
            {"2016 Sat, 5 Apr 2008 15:12:51 +0000", "yyyy d MMM yy:ss Z", "yyyy EE, d MMM ss Z"},
            {"Sat, 5 Apr 2008 15:12:51 +0000", "d MMM yyyy Z", "EE, d MMM yyyy Hss Z"},
            {"2016_01_01T10:00:00Z", "yyyy_MM_dd'T'ss'Z'"},
            {"2016-01-01 10:00", "MM-dd Z", "EE-MM-dd HH", "Z dd-dd HH:mm"},
            {"2016_01_01 10:00 +0000", "yyyy-MM_dd HH:mm Z"},
            {"2016-01-01 10:00:00 +0000", "yyyy_MM_dd HH:s Z", "'bad format'"},
            {"2016-01-01 10:00 +0000", "MM-d HH:mm", "yyyy-MM-dmm Z"},
            {"2016-01-02 10:00 +0000", "yyyy-Mmm Z", "yyyy-M HH:mm Z"}
        };

        for (String[] test : tests) {
            RepositoryImplementation repository = new RepositoryImplementation();
            repository.setDatePatterns(Arrays.copyOfRange(test, 1, test.length));
            assertThrows(ParseException.class, () -> repository.parse(test[0]));
        }
    }

    @Test
    void testConcurrentDateFormatParsing() throws Exception {
        RepositoryImplementation repository = new RepositoryImplementation();
        repository.setDatePatterns(new String[]{"yyyy-MM-dd HH:mm:ss Z", "yyyy/MM/dd HH:mm:ss"});
        DateFormat sharedFormat = repository.getDateFormat();

        String[] inputs = {
            "2016-01-01 10:00:00 +0000",
            "2019-06-15 23:45:12 +0200",
            "2022/11/30 08:15:30",
            "2025-02-28 14:05:09 -0500"
        };
        Date[] expected = new Date[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            expected[i] = repository.parse(inputs[i]);
        }

        int threads = 8;
        int iterations = 200;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Void>> futures = new ArrayList<>();

        try {
            for (int t = 0; t < threads; t++) {
                final int threadIdx = t;
                futures.add(executor.submit((Callable<Void>) () -> {
                    ready.countDown();
                    start.await(10, TimeUnit.SECONDS);
                    for (int i = 0; i < iterations; i++) {
                        int idx = (threadIdx + i) % inputs.length;
                        assertEquals(expected[idx], sharedFormat.parse(inputs[idx]));
                        assertEquals(expected[idx], repository.parse(inputs[idx]));
                    }
                    return null;
                }));
            }
            ready.await(10, TimeUnit.SECONDS);
            start.countDown();
            for (Future<Void> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void testDateFormatUpdatesWhenPatternsChange() throws ParseException {
        RepositoryImplementation repository = new RepositoryImplementation();
        repository.setDatePatterns(new String[]{"yyyy-MM-dd"});
        Date expectedFirst = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).parse("2020-03-10");
        assertEquals(expectedFirst, repository.parse("2020-03-10"));

        repository.setDatePatterns(new String[]{"yyyy/MM/dd HH:mm"});
        assertThrows(ParseException.class, () -> repository.parse("2020-03-10"));
        Date expectedSecond = new SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.ENGLISH).parse("2020/03/10 12:30");
        assertEquals(expectedSecond, repository.parse("2020/03/10 12:30"));
    }

    private static class RepositoryImplementation extends Repository {
        private static final long serialVersionUID = 1686223058901603237L;

        @Override
        public boolean fileHasHistory(File file) {
            return false;
        }

        @Override
        public boolean hasHistoryForDirectories() {
            return false;
        }

        @Override
        public History getHistory(File file) throws HistoryException {
            return null;
        }

        @Override
        boolean getHistoryGet(OutputStream out, String parent, String basename, String rev) {
            return false;
        }

        @Override
        public boolean fileHasAnnotation(File file) {
            return false;
        }

        @Override
        public Annotation annotate(File file, String revision) throws IOException {
            return null;
        }

        @Override
        public boolean isRepositoryFor(File file, CommandTimeoutType cmdType) {
            return false;
        }

        @Override
        public String determineParent(CommandTimeoutType cmdType) throws IOException {
            return "";
        }

        @Override
        public String determineBranch(CommandTimeoutType cmdType) throws IOException {
            return "";
        }

        @Override
        String determineCurrentVersion(CommandTimeoutType cmdType) throws IOException {
            return null;
        }
    }
}
