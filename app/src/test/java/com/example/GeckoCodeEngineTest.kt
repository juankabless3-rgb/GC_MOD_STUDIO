package com.example

import com.example.core.nintendont.GeckoCodeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GeckoCodeEngineTest {
    @Test fun buildsNintendontGctForUsaInfiniteCash() {
        val bytes = GeckoCodeEngine.buildGct(
            "GNWE69",
            listOf(GeckoCodeEngine.defJamUsaInfiniteCash)
        )
        assertEquals(32, bytes.size)
        assertTrue(bytes.copyOfRange(0, 8).contentEquals(
            byteArrayOf(0, 0xD0.toByte(), 0xC0.toByte(), 0xDE.toByte(), 0, 0xD0.toByte(), 0xC0.toByte(), 0xDE.toByte())
        ))
        assertTrue(bytes.copyOfRange(8, 16).contentEquals(byteArrayOf(0x04, 0x44, 0x77, 0xE0.toByte(), 0x05, 0xF5.toByte(), 0xE0.toByte(), 0xFF.toByte())))
        assertTrue(bytes.copyOfRange(24, 32).contentEquals(byteArrayOf(0xF0.toByte(), 0, 0, 0, 0, 0, 0, 0)))
    }

    @Test fun rejectsWrongGameId() {
        assertThrows(IllegalArgumentException::class.java) {
            GeckoCodeEngine.buildGct("GNWP69", listOf(GeckoCodeEngine.defJamUsaInfiniteCash))
        }
    }
}
