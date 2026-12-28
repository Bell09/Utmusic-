package com.usic.player.data

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineModeTest {

    @Test
    fun isEnabledDefaultFalse() {
        assertFalse(OfflineMode.enabled)
    }

    @Test
    fun setEnabled_trueMakesItTrue() {
        try {
            OfflineMode.setEnabled(true)
            assertTrue(OfflineMode.enabled)
        } finally {
            OfflineMode.setEnabled(false)
        }
    }

    @Test
    fun requireOnline_throwsWhenEnabled() {
        OfflineMode.setEnabled(true)
        try {
            var threw = false
            try {
                OfflineMode.requireOnline()
            } catch (_: IOException) {
                threw = true
            }
            assertTrue(threw)
        } finally {
            OfflineMode.setEnabled(false)
        }
    }
}
