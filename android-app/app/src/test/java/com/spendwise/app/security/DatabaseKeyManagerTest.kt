package com.spendwise.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DatabaseKeyManagerTest {

    @Test
    fun generatesUnique256BitCryptographicPassphrases() {
        val keyA = DatabaseKeyManager.generateRandomKeyBytes()
        val keyB = DatabaseKeyManager.generateRandomKeyBytes()

        assertEquals(32, keyA.size)
        assertEquals(32, keyB.size)
        assertFalse(keyA.contentEquals(keyB))
    }
}
