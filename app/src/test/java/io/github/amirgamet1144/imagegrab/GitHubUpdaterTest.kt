package io.github.amirgamet1144.imagegrab

import io.github.amirgamet1144.imagegrab.data.update.GitHubUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdaterTest {

    @Test
    fun equalVersionsWithTrailingZerosMatch() {
        assertEquals(0, GitHubUpdater.compareVersions("1.2", "1.2.0"))
        assertEquals(0, GitHubUpdater.compareVersions("v1.1.0", "1.1.0"))
        assertFalse(GitHubUpdater.isVersionNewer("1.2.0", "1.2"))
        assertFalse(GitHubUpdater.isVersionNewer("1.2", "1.2.0"))
    }

    @Test
    fun numericSegmentsCompareNumerically() {
        assertTrue(GitHubUpdater.isVersionNewer("1.10.0", "1.2.3"))
        assertTrue(GitHubUpdater.isVersionNewer("v2.0", "1.99.9"))
        assertFalse(GitHubUpdater.isVersionNewer("1.2.3", "1.10.0"))
    }

    @Test
    fun prereleaseTagsRankBelowStableRelease() {
        assertFalse(GitHubUpdater.isVersionNewer("v1.2.0-beta.1", "1.2.0"))
        assertTrue(GitHubUpdater.isVersionNewer("1.2.0", "1.2.0-beta.1"))
        assertTrue(GitHubUpdater.isVersionNewer("1.2.0-rc.2", "1.2.0-rc.1"))
    }
}
