package com.littlekt.util

import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals

class UniqueIdThreadTests {

    @Test
    fun test_threads_that_ask_for_the_first_id_together_get_different_ones() {
        val threads = Executors.newFixedThreadPool(THREADS)
        try {
            repeat(TYPES) { depth ->
                val type = Class.forName("[".repeat(depth + 1) + "I").kotlin
                val together = CyclicBarrier(THREADS)
                val ids =
                    threads
                        .invokeAll(
                            List(THREADS) {
                                Callable {
                                    together.await()
                                    UniqueId.next(type)
                                }
                            }
                        )
                        .map { it.get() }
                assertEquals((1..THREADS).toList(), ids.sorted())
            }
        } finally {
            threads.shutdown()
        }
    }

    private companion object {
        const val THREADS = 8
        const val TYPES = 250
    }
}
