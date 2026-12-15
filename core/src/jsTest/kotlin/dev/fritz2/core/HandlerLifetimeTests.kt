package dev.fritz2.core

import dev.fritz2.runTest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

/**
 * A connection made by `handledBy` lives as long as the shorter of both jobs: the one of the calling context and the
 * one of the [Store]. Each test observes the connection by the number of subscribers of its source:
 * ```
 * source.subscriptionCount.value   // 1 while connected, 0 afterwards
 * ```
 */
class HandlerLifetimeTests {

    @Test
    fun connectionEndsWithTheJobOfTheStore() = runTest {
        val storeJob = Job()
        val store: Store<Int> = storeOf(0, storeJob)
        val source = MutableSharedFlow<Int>()
        WithJob(Job()).run { source handledBy store.update }
        delay(100.milliseconds)

        storeJob.cancel()
        delay(100.milliseconds)

        assertEquals(0, source.subscriptionCount.value)
    }

    @Test
    fun connectionEndsWithTheJobOfTheCallingContext() = runTest {
        val store: Store<Int> = storeOf(0, Job())
        val source = MutableSharedFlow<Int>()
        val contextJob = Job()
        WithJob(contextJob).run { source handledBy store.update }
        delay(100.milliseconds)

        contextJob.cancel()
        delay(100.milliseconds)

        assertEquals(0, source.subscriptionCount.value)
    }
}
