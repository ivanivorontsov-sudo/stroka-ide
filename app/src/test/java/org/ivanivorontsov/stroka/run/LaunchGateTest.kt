package org.ivanivorontsov.stroka.run

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchGateTest {
    @Test
    fun firstLaunchAfterOpenWaitsForReadyThenRunsOnce() {
        val g = LaunchGate()
        val gen = g.start("run1")
        assertFalse(g.isReady)
        assertEquals("run1", g.onReady(gen))
        assertNull("повторная готовность не должна запускать второй раз", g.onReady(gen))
        assertTrue(g.delivered)
    }

    @Test
    fun readyBeforeStartOfNextRunDoesNotLeakIntoIt() {
        val g = LaunchGate()
        val first = g.start("a")
        assertEquals("a", g.onReady(first))
        val second = g.start("b")
        // запоздалый сигнал прошлой страницы
        assertNull(g.onReady(first))
        assertFalse(g.delivered)
        assertEquals("b", g.onReady(second))
    }

    @Test
    fun manyRunsInARowIncludingStopAndErrorAlwaysDeliver() {
        val g = LaunchGate()
        var prev = -1
        for (i in 1..50) {
            val gen = g.start("run$i")
            if (prev >= 0 && i % 4 != 2) assertNull("запоздавшая готовность прошлого запуска", g.onReady(prev))
            when (i % 4) {
                0 -> { g.cancel(); assertNull(g.onReady(gen)); prev = gen } // остановка посреди запуска до готовности
                1 -> { assertEquals("run$i", g.onReady(gen)); prev = gen } // обычный
                2 -> { assertNull(g.onReady(gen - 1)); assertEquals("run$i", g.onReady(gen)); prev = gen } // с чужим сигналом
                else -> { assertEquals("run$i", g.onReady(gen)); g.cancel(); prev = gen } // остановка после старта (ошибка)
            }
        }
    }

    @Test
    fun cancelDropsPendingScript() {
        val g = LaunchGate()
        val gen = g.start("x")
        g.cancel()
        assertNull(g.onReady(gen))
        assertFalse(g.hasPending)
    }
}
