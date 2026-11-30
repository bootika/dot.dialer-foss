package dev.goodwy.rphone.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLogObserverAccessTest {
    @Test fun permissionLossDetachesAndRestoredAccessRegistersOnce() {
        var permitted = false
        var registrations = 0
        var removals = 0
        val access = CallLogObserverAccess(
            canRead = { permitted },
            register = { registrations++ },
            unregister = { removals++ },
            onFailure = { throw AssertionError(it) },
        )

        assertFalse(access.update())
        assertEquals(0, registrations)
        access.close()
        assertEquals(0, removals)

        permitted = true
        assertTrue(access.update())
        assertTrue(access.update())
        assertEquals(1, registrations)

        permitted = false
        assertFalse(access.update())
        assertFalse(access.registered)
        assertEquals(1, removals)

        permitted = true
        assertTrue(access.update())
        assertEquals(2, registrations)
        access.close()
        access.close()
        assertEquals(2, removals)
    }

    @Test fun providerRefusalDespiteGrantIsRecoverable() {
        var mayRegister = false
        val failures = mutableListOf<RuntimeException>()
        var attempts = 0
        var removals = 0
        val access = CallLogObserverAccess(
            canRead = { true },
            register = {
                attempts++
                if (!mayRegister) throw SecurityException()
            },
            unregister = {
                removals++
                throw SecurityException()
            },
            onFailure = { failures.add(it) },
        )

        assertFalse(access.update())
        assertFalse(access.registered)
        access.close()
        assertEquals(0, removals)

        mayRegister = true
        assertTrue(access.update())
        assertEquals(2, attempts)
        access.close()
        assertFalse(access.registered)
        assertEquals(1, removals)
        assertEquals(2, failures.filterIsInstance<SecurityException>().size)
    }
}
