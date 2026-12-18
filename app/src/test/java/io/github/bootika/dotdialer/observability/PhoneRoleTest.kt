package io.github.bootika.dotdialer.observability

import org.junit.Assert.*
import org.junit.Test

class PhoneRoleTest {
    @Test fun existingAndNewAreDistinct() {
        val first = RoleDay.observe(null, PhoneRole.OPEN, true, 123)
        assertEquals(1, first.flags)
        assertEquals(123L, first.first)
        val off = RoleDay.observe(null, PhoneRole.REQUEST, false, 50)
        val on = RoleDay.observe(off, PhoneRole.ACCEPT, true, 70)
        assertEquals(6, on.flags)
        assertEquals(70L, on.first)
        assertEquals(70L, on.changed)
    }

    @Test fun dailyDedupAndRecovery() {
        val start = RoleDay.observe(null, PhoneRole.USE, true, 1)
        val loss = RoleDay.observe(start, PhoneRole.OPEN, false, 2)
        assertEquals(8192 + 33, loss.flags)
        val restored = RoleDay.observe(loss, PhoneRole.OPEN, true, 3)
        assertEquals(16384 + 8192 + 33, restored.flags)
        val next = RoleDay.observe(restored, PhoneRole.OPEN, true, 86400000)
        assertEquals(1, next.flags)
        assertEquals(1L, next.first)
        assertEquals(3L, next.changed)
        assertNull(PhoneRole.denied("unknown"))
        assertEquals(PhoneRole.CONTACTS, PhoneRole.denied("android.permission.WRITE_CONTACTS"))
    }
}
