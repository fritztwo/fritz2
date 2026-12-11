package dev.fritz2.core

import dev.fritz2.runTest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.milliseconds

/**
 * A store implemented by delegation, which connects the given [source] within its own `init` block on its own job.
 * Declared outside of any test, so no [WithJob] of `runTest` can help out.
 *
 * ```
 * Mirror(Job(), source.data).current   // follows the values of `source`
 * ```
 */
private class Mirror(parent: Job, source: Flow<Int>) : Store<Int> by storeOf(0, parent) {
    init {
        WithJob(this.job).run { source handledBy update }
    }
}

class WithJobFactoryTests {

    @Test
    fun delegatingStoreCanConnectFlowsInItsInitBlock() = runTest {
        val source = storeOf(0)
        val sut = Mirror(Job(), source.data)

        source.update(42)
        delay(100.milliseconds)

        assertEquals(42, sut.current)
    }

    @Test
    fun usesGivenJob() = runTest {
        val given = Job()

        val sut = WithJob(given)

        assertSame(given, sut.job)
    }

    @Test
    fun reportsErrorsToGivenErrorHandler() = runTest {
        val errors: MutableList<String?> = mutableListOf()
        val sut = WithJob(Job()) { cause -> errors += cause.message }

        sut.run { flowOf(1) handledBy { throw IllegalStateException("boom") } }
        delay(100.milliseconds)

        assertEquals(listOf<String?>("boom"), errors)
    }

    @Test
    fun connectionEndsWithGivenJob() = runTest {
        val source = storeOf(0)
        val target = storeOf(0)
        val given = Job()
        WithJob(given).run { source.data handledBy target.update }
        delay(100.milliseconds)

        given.cancel()
        source.update(42)
        delay(100.milliseconds)

        assertEquals(0, target.current)
    }
}
