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
 * Copyright (c) 2026, Maxerns.
 */
package org.opengrok.indexer.history;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.transport.URIish;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opengrok.indexer.configuration.RuntimeEnvironment;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

class RepoRepositoryTest {

    private final RuntimeEnvironment env = RuntimeEnvironment.getInstance();
    private String originalSourceRoot;
    private Path checkout;

    @BeforeEach
    void setUp(@TempDir Path sourceRoot) throws IOException {
        originalSourceRoot = env.getSourceRootPath();
        env.setSourceRoot(sourceRoot.toString());
        checkout = sourceRoot.resolve("checkout");
        Files.createDirectories(checkout.resolve(".repo"));
    }

    @AfterEach
    void tearDown() {
        env.setSourceRoot(originalSourceRoot);
    }

    @Test
    void testManifestRemoteAndUpstreamBranch() throws Exception {
        Path remote = checkout.resolveSibling("remote");
        try (Git git = Git.init().setDirectory(remote.toFile()).setInitialBranch("release/1").call()) {
            git.commit().setMessage("Initial commit").setAllowEmpty(true)
                    .setAuthor("Test", "test@example.org").setCommitter("Test", "test@example.org").call();
        }

        String url = remote.toUri().toString();
        try (Git git = Git.cloneRepository().setURI(url).setRemote("upstream")
                .setDirectory(checkout.resolve(".repo/manifests").toFile())
                .setGitDir(checkout.resolve(".repo/manifests.git").toFile()).call()) {
            git.branchRename().setNewName("default").call();
        }

        Repository repo = RepositoryFactory.getRepository(checkout.toFile());
        assertInstanceOf(RepoRepository.class, repo);
        assertAll(() -> assertEquals(url, repo.getParent()),
                () -> assertEquals("upstream/release/1", repo.getBranch()));
    }

    @Test
    void testManifestWithoutUpstream() throws Exception {
        String url = "https://example.org/manifest.git";
        try (Git git = Git.init().setDirectory(checkout.resolve(".repo/manifests").toFile()).call()) {
            git.remoteAdd().setName("origin").setUri(new URIish(url)).call();
        }

        Repository repo = RepositoryFactory.getRepository(checkout.toFile());
        assertEquals(url, repo.getParent());
        assertNull(repo.getBranch());
    }

    @Test
    void testMissingRemoteUrlAndTrackingRef() throws Exception {
        try (Git git = Git.init().setDirectory(checkout.resolve(".repo/manifests").toFile())
                .setInitialBranch("default").call()) {
            var config = git.getRepository().getConfig();
            config.setString("remote", "origin", "fetch", "+refs/heads/*:refs/remotes/origin/*");
            config.setString("branch", "default", "remote", "origin");
            config.setString("branch", "default", "merge", "refs/heads/gone");
            config.save();
        }

        RepoRepository repo = new RepoRepository();
        repo.setDirectoryName(checkout.toFile());
        assertNull(repo.determineParent());
        assertNull(repo.determineBranch());
    }

    @Test
    void testMissingManifest() throws IOException {
        RepoRepository repo = new RepoRepository();
        repo.setDirectoryName(checkout.toFile());
        assertNull(repo.determineParent());
        assertNull(repo.determineBranch());
    }
}
