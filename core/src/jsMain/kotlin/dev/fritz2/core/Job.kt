package dev.fritz2.core

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.w3c.dom.events.Event

/**
 * Prints [Exception] to error-[console] by ignoring [CollectionLensGetException].
 */
internal fun printErrorIgnoreLensException(cause: Throwable) {
    when(cause) {
        is CollectionLensGetException -> {}
        else -> console.error(cause)
    }
}

/**
 * Marks a class that it has a [Job] to start coroutines with.
 */
interface WithJob {

    /**
     * [Job] for launching coroutines in.
     */
    val job: Job

    /**
     * Default error handler printing the error to console.
     *
     * @param cause Throwable to handle
     */
    fun errorHandler(cause: Throwable): Unit = printErrorIgnoreLensException(cause)

    /**
     * Connects a [Flow] to a [Handler].
     *
     * @param handler [Handler] that will be called for each action/event on the [Flow]
     * @receiver [Flow] of action/events to bind to a [Handler]
     */
    infix fun <A> Flow<A>.handledBy(handler: Handler<A>) = handler.process(this, job)

    /**
     * Connects a [Flow] to a suspendable [execute] function.
     *
     * @param execute function that will be called for each action/event on the [Flow]
     * @receiver [Flow] of action/events to bind to
     */
    infix fun <A> Flow<A>.handledBy(execute: suspend (A) -> Unit) =
        this.onEach { withContext(NonCancellable) { execute(it) } }.catch { errorHandler(it) }
            .launchIn(MainScope() + job)


    /**
     * Connects [Event]s to a [Handler].
     *
     * @receiver [Flow] which contains the [Event]
     * @param handler that will handle the fired [Event]
     */
    infix fun <E : Event> Flow<E>.handledBy(handler: Handler<Unit>) =
        handler.process(this.map { }, job)

    /**
     * Connects a [Flow] to a suspendable [execute] function.
     *
     * @receiver [Flow] which contains the [Event]
     * @param execute function that will handle the fired [Event]
     */
    infix fun <E : Event> Flow<E>.handledBy(execute: suspend (E) -> Unit) =
        this.onEach { withContext(NonCancellable) { execute(it) } }.catch { errorHandler(it) }
            .launchIn(MainScope() + job)



}

/**
 * Creates a [WithJob]-context for an explicitly given [job], e.g. to use [WithJob.handledBy] where no such context is
 * available, like within an object implementing a [Store] interface by delegation.
 *
 * As everywhere outside a [RenderContext], the [job] must be passed explicitly: choose the one that defines how long
 * the connections should live. Inside a store, this is typically the job of the store itself:
 * ```kotlin
 * object PersonStore : Store<Person> by storeOf(Person(), job = Job()) {
 *     val save: Handler<Unit> = handle { person -> PersonListStore.add(person); Person() }
 *
 *     init {
 *         WithJob(job).run { saveRequests handledBy save }
 *         //      ^^^
 *         //      the job of the store: the connection lives as long as the store
 *     }
 * }
 * ```
 *
 * Beware that a newly created `Job()` is never cancelled automatically. Inside a [RenderContext] use its own
 * [WithJob]-context instead, which is cancelled by re-rendering.
 *
 * @param job [Job] all connections are bound to
 * @param errorHandler handles errors of connections to suspendable functions; prints them to the console by default
 */
fun WithJob(job: Job, errorHandler: (Throwable) -> Unit = ::printErrorIgnoreLensException): WithJob {
    val handleError: (Throwable) -> Unit = errorHandler
    val givenJob: Job = job
    return object : WithJob {
        override val job: Job = givenJob
        override fun errorHandler(cause: Throwable): Unit = handleError(cause)
    }
}
