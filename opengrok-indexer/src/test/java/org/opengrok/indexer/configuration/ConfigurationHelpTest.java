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
 * Copyright (c) 2018, Chris Fraire <cfraire@me.com>.
 */
package org.opengrok.indexer.configuration;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Represents a container for tests of {@link ConfigurationHelp}.
 */
class ConfigurationHelpTest {
    @Test
    void shouldCreateReadableUsage() {
        String samples = ConfigurationHelp.getSamples();
        assertFalse(samples.isEmpty(), "samples are not empty");
        assertTrue(samples.contains("<?"), "samples contains \"<?\"");
        assertTrue(samples.contains("user-defined"), "samples contains \"user-defined\"");
    }

    @Test
    void shouldShowSuggesterConfigOnlyInItsOwnSample() {
        String[] sections = ConfigurationHelp.getSamples().split("(?m)^  <!-- Sample for ");
        String suggesterProperty = "property=\"suggesterConfig\"";
        assertEquals(0, Arrays.stream(sections)
                .filter(section -> !section.startsWith("setSuggesterConfig.") && section.contains(suggesterProperty))
                .count(), "Other examples should omit the suggester configuration.");
        assertTrue(Arrays.stream(sections)
                .anyMatch(section -> section.startsWith("setSuggesterConfig.") && section.contains(suggesterProperty)),
                "The dedicated suggester example should contain its configuration.");
    }
}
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
 * Copyright (c) 2018, Chris Fraire <cfraire@me.com>.
 */
package org.opengrok.indexer.configuration;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Represents a container for tests of {@link ConfigurationHelp}.
 */
class ConfigurationHelpTest {
    @Test
    void shouldCreateReadableUsage() {
        String samples = ConfigurationHelp.getSamples();
        assertFalse(samples.isEmpty(), "samples are not empty");
        assertTrue(samples.contains("<?"), "samples contains \"<?\"");
        assertTrue(samples.contains("user-defined"), "samples contains \"user-defined\"");
    }

    @Test
    void shouldShowSuggesterConfigOnlyInItsOwnSample() {
        String[] sections = ConfigurationHelp.getSamples().split("(?m)^  <!-- Sample for ");
        String suggesterProperty = "property=\"suggesterConfig\"";
        assertEquals(0, Arrays.stream(sections)
                .filter(section -> !section.startsWith("setSuggesterConfig.") && section.contains(suggesterProperty))
                .count(), "Other examples should omit the suggester configuration.");
        assertTrue(Arrays.stream(sections)
                .anyMatch(section -> section.startsWith("setSuggesterConfig.") && section.contains(suggesterProperty)),
                "The dedicated suggester example should contain its configuration.");
    }
}

