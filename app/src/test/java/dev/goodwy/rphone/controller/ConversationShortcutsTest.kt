package dev.goodwy.rphone.controller

import android.app.Application
import android.content.Context
import android.graphics.Color
import androidx.core.app.Person
import androidx.core.graphics.createBitmap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConversationShortcutsTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private fun caller(name: String, color: Int = Color.BLUE) = CallNotificationIdentity(
        name, "5550100", createBitmap(12, 12).apply { eraseColor(color) },
        Person.Builder().setKey("test-contact").setName(name).build(),
    )

    @Test fun slowBinderNeverBlocksCallerAndRepeatedUpdatesAreCoalesced() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val seen = CopyOnWriteArrayList<String>()
        val origin = Thread.currentThread()
        val queue = ConversationShortcuts { _, identity ->
            seen.add(if (Thread.currentThread() === origin) "wrong thread" else identity.name)
            started.countDown()
            if (!release.await(5, TimeUnit.SECONDS)) seen.add("timed out")
            if (identity.name == "Updated") finished.countDown()
            true
        }
        try {
            assertEquals("test-contact", queue.enqueue(app, caller("First")))
            assertTrue(started.await(5, TimeUnit.SECONDS))
            repeat(10) { queue.enqueue(app, caller("First")) }
            queue.enqueue(app, caller("First", Color.RED))
            queue.enqueue(app, caller("Updated"))
            assertEquals(listOf("First"), seen.toList())
        } finally { release.countDown() }
        assertTrue(finished.await(5, TimeUnit.SECONDS))
        assertEquals(listOf("First", "First", "Updated"), seen.toList())
    }

    @Test fun failuresCanRetryAndPrivateNumbersAreSkipped() {
        val attempts = AtomicInteger()
        val completed = CountDownLatch(1)
        val queue = ConversationShortcuts { _, _ ->
            when (attempts.incrementAndGet()) {
                1 -> throw SecurityException()
                2 -> false
                else -> { completed.countDown(); true }
            }
        }
        val item = caller("Test")
        assertNull(queue.enqueue(app, item.copy(number = "")))
        repeat(3) { queue.enqueue(app, item) }
        assertTrue(completed.await(5, TimeUnit.SECONDS))
        assertEquals(3, attempts.get())
    }
}
