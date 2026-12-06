package com.contextbridge.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    @Test fun newer() {
        assertTrue(Updater.isNewer("v0.6.1", "0.6.0"))
        assertTrue(Updater.isNewer("v0.10.0", "0.9.9"))
        assertTrue(Updater.isNewer("v1.0", "0.99.99"))
        assertTrue(Updater.isNewer("v0.6.0.1", "0.6.0"))
    }

    @Test fun notNewer() {
        assertFalse(Updater.isNewer("v0.6.0", "0.6.0"))
        assertFalse(Updater.isNewer("v0.5.9", "0.6.0"))
        assertFalse(Updater.isNewer("v0.6", "0.6.0"))
        assertFalse(Updater.isNewer("v0.6.0", "0.6.0-debug"))
    }
}
