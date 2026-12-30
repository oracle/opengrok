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

(function () {
    const preview = document.getElementById("xref-preview");
    const fullView = document.getElementById("xref-full-view");
    const first = Number(preview.dataset.first);
    const last = Number(preview.dataset.last);

    function showLinkedLine() {
        const match = /^#([1-9]\d*)(?:-\d+)?$/.exec(window.location.hash);
        if (!match) {
            return;
        }
        const line = Number(match[1]);
        if (!Number.isSafeInteger(line)) {
            return;
        }

        fullView.hash = window.location.hash;
        if (line < first || line > last) {
            const url = new URL(window.location.href);
            if (url.searchParams.get("line") !== match[1]) {
                url.searchParams.set("line", match[1]);
                window.location.replace(url);
            }
        }
    }

    window.addEventListener("hashchange", showLinkedLine);
    showLinkedLine();
})();
