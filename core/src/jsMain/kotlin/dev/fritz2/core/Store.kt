package dev.fritz2.core

import kotlinx.atomicfu.atomic
import kotlinx.browser.window
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.*
import org.w3c.dom.events.Event

/**
 * Defines a type for transforming one value into the next
 */
typealias Update<D> = suspend (D) -> D

/**
 * [Store] interface is the main type for all two-way data binding activities.
 */
interface Store<D> {

    /**
     * [Job] for launching coroutines in.
     */
    val job: Job

    /**
     * [id] of this [Store].
     * ids of depending [Store]s are concatenated and separated by a dot.
     */
    val id: String

    /**
     * Path of this [Store] derived from the underlying model.
     * Paths of depending [Store]s are concatenated and separated by a dot.
     */
    val path: String

    /**
     * the [Flow] representing the current value of the [Store]. Use this to bind it to ui-elements or derive calculated values by using [map] for example.
     */
    val data: Flow<D>

    /**
     * represents the current value of the [Store]
     */
    val current: D

    /**
     * a simple [SimpleHandler] that just takes the given action-value as the new value for the [Store].
     */
    val update: Handler<D>

    /**
     * abstract method defining, how this [Store] handles an [Update]
     *
     * @param update the [Update] to handle
     */
    suspend fun enqueue(update: Update<D>)

    /**
     * Factory method to create a [SimpleHandler] mapping the actual value of the [Store] and a given Action to a new value.
     *
     * @param execute lambda that is executed whenever a new action-value appears on the connected event-[Flow].
     */
    fun <A> handle(
        execute: suspend (D, A) -> D
    ) = SimpleHandler<A> { flow, job ->
        val executeJob = flow.onEach { enqueue { d -> withContext(NonCancellable) { execute(d, it) } } }
            .catch { d -> errorHandler(d) }
            .launchIn(MainScope() + job)
        executeJob.cancelWhenCompleted(this.job)
    }

    /**
     * Factory method to create a [SimpleHandler] that does not take an Action
     *
     * @param execute lambda that is executed for each event on the connected [Flow]
     */
    fun handle(
        execute: suspend (D) -> D
    ) = SimpleHandler<Unit> { flow, job ->
        val executeJob = flow.onEach { enqueue { d -> withContext(NonCancellable) { execute(d) } } }
            .catch { d -> errorHandler(d) }
            .launchIn(MainScope() + job)
        executeJob.cancelWhenCompleted(this.job)
    }

    /**
     * Factory method to create a [EmittingHandler] taking an action-value and the current store value to derive the new value.
     * An [EmittingHandler] is a [Flow] by itself and can therefore be connected to other [SimpleHandler]s even in other [Store]s.
     *
     * @param execute lambda that is executed for each action-value on the connected [Flow]. You can emit values from this lambda.
     */
    fun <A, E> handleAndEmit(
        execute: suspend FlowCollector<E>.(D, A) -> D
    ) = EmittingHandler<A, E>({ inFlow, outFlow, job ->
        val executeJob = inFlow.onEach { enqueue { d -> withContext(NonCancellable) { outFlow.execute(d, it) } } }
            .catch { d -> errorHandler(d) }
            .launchIn(MainScope() + job)
        executeJob.cancelWhenCompleted(this.job)
    })

    /**
     * factory method to create an [EmittingHandler] that does not take an action in it's [execute]-lambda.
     *
     * @param execute lambda that is executed for each event on the connected [Flow]. You can emit values from this lambda.
     */
    fun <E> handleAndEmit(
        execute: suspend FlowCollector<E>.(D) -> D
    ) =
        EmittingHandler<Unit, E>({ inFlow, outFlow, job ->
            val executeJob = inFlow.onEach { enqueue { d -> withContext(NonCancellable) { outFlow.execute(d) } } }
                .catch { d -> errorHandler(d) }
                .launchIn(MainScope() + job)
            executeJob.cancelWhenCompleted(this.job)
        })

    /**
     * factory method to create an [EmittingHandler] taking an action-value and the current store value but does
     * not derive a new value from both. The actual value is just passed through, so it is all about dealing
     * with some *side effect* by calling the [FlowCollector.emit] function from within the [execute] parameter.
     *
     * @see handleAndEmit
     *
     * @param execute lambda that is executed for each action-value on the connected [Flow]. You should emit values
     * from this lambda.
     */
    fun <A, E> handleOnlyEmit(execute: suspend FlowCollector<E>.(D, A) -> Unit): EmittingHandler<A, E> =
        handleAndEmit { state, payload ->
            execute(state, payload)
            state
        }

    /**
     * factory method to create an [EmittingHandler] taking the current store value but does not derive a new value
     * from it. The actual value is just passed through, so it is all about dealing with some *side effect*
     * by calling the [FlowCollector.emit] function from within the [execute] parameter.
     *
     * @see handleAndEmit
     *
     * @param execute lambda that is executed for each action-value on the connected [Flow]. You should emit values
     * from this lambda.
     */
    fun <E> handleOnlyEmit(execute: suspend FlowCollector<E>.(D) -> Unit): EmittingHandler<Unit, E> =
        handleAndEmit { state, payload ->
            execute(state)
            state
        }

    /**
     * Default error handler printing the error to console.
     *
     * @param cause Throwable to handle
     */
    fun errorHandler(cause: Throwable): Unit = printErrorIgnoreLensException(cause)

    /**
     * Creates a new [Store] that contains data derived by a given [Lens].
     *
     * @param lens: a [Lens] describing the two-way data binding of the derived [Store].
     */
    fun <X> map(lens: Lens<D, X>): Store<X> = SubStore(this, lens)
}

/**
 * A [Store] can be initialized with a given value.
 *
 * @param initialData first current value of this [Store]
 * @param job Job to be used by the [Store]
 * @param id id of this [Store]. Ids of derived [Store]s will be concatenated.
 */
open class RootStore<D>(
    initialData: D,
    job: Job,
    override val id: String = Id.next()
) : Store<D> {
    override val path: String by lazy { id.substringAfter(".", "").let { if (it.isNotBlank()) ".$it" else "" } }

    private val state: MutableStateFlow<D> = MutableStateFlow(initialData)
    private val queue = Channel<Update<D>>(Channel.UNLIMITED)

    /**
     * [Job] used as parent job on all coroutines started in [Handler]s in the scope of this [Store]
     */
    final override val job: Job = (MainScope() + job).launch(start = CoroutineStart.UNDISPATCHED) {
        activeJobs.incrementAndGet()
        queue.consumeEach { update ->
            try {
                state.value = update(state.value)
            } catch (t: Throwable) {
                errorHandler(t)
            }
        }
    }.apply { invokeOnCompletion { activeJobs.decrementAndGet() } }

    /**
     * Emits a [Flow] with the current data of this [Store].
     * The [Flow] internal data is only changed, when the value differs from the last one to avoid calculations
     * and updates that are not necessary.
     *
     * Actual data therefore is derived by applying the updates on the internal channel one by one to get the next value.
     */
    final override val data: Flow<D> = flow {
        try {
            activeFlows.incrementAndGet()
            emit(state)
            this@RootStore.job.join()
            emit(emptyFlow())
        } finally {
            activeFlows.decrementAndGet()
        }
    }.flatMapLatest { it }

    /**
     * Represents the current data of this [Store].
     */
    override val current: D
        get() = state.value

    /**
     * in a [RootStore] an [Update] is handled by applying it to the internal [StateFlow].
     */
    override suspend fun enqueue(update: Update<D>): Unit = queue.send(update)

    /**
     * a simple [SimpleHandler] that just takes the given action-value as the new value for the [Store].
     */
    override val update = this.handle<D> { _, newValue -> newValue }

    private val withJob = object : WithJob {
        override val job: Job = this@RootStore.job
        override fun errorHandler(cause: Throwable) = this@RootStore.errorHandler(cause)
    }

    /**
     * Allows to use the [WithJob]-Context of this Store and to run [handledBy] on the Store-Job.
     *
     * Deprecated, because it carries the job of this [Store] into any foreign context without making that visible at
     * the call site, e.g. inside a [RenderContext], where the connection then survives each re-rendering. Create the
     * context explicitly instead, so the call site shows which job the connections are bound to:
     * ```kotlin
     * object MyStore : RootStore<String>("", job = Job()) {
     *     init {
     *         WithJob(job, ::errorHandler).run { myFunction() }
     *     }
     * }
     * ```
     */
    @Deprecated(
        "Carries the job of the store into foreign contexts. Create the context explicitly by " +
            "`WithJob(job, ::errorHandler)`, so the call site shows which job the connections are bound to. " +
            "`runWithJob` will be removed in the next major version.",
        ReplaceWith("WithJob(this.job, this::errorHandler).run(init)", "dev.fritz2.core.WithJob"),
    )
    fun runWithJob(init: WithJob.() -> Unit): Unit = withJob.init()

    /**
     * Runs [init] within the [WithJob]-context of this store, i.e. on its job and with its [errorHandler].
     *
     * Used by the `protected` [handledBy] functions only, so the job of this store stays inside the store.
     */
    private fun inStoreContext(init: WithJob.() -> Unit): Unit = withJob.init()

    /**
     * Connects a [Flow] to a [Handler].
     *
     * @param handler [Handler] that will be called for each action/event on the [Flow]
     * @receiver [Flow] of action/events to bind to a [Handler]
     */
    protected infix fun <A> Flow<A>.handledBy(handler: Handler<A>) = inStoreContext { this@handledBy handledBy handler }

    /**
     * Connects a [Flow] to a suspendable [execute] function.
     *
     * @param execute function that will be called for each action/event on the [Flow]
     * @receiver [Flow] of action/events to bind to
     */
    protected infix fun <A> Flow<A>.handledBy(execute: suspend (A) -> Unit) =
        inStoreContext { this@handledBy handledBy execute }

    /**
     * Connects [Event]s to a [Handler].
     *
     * @receiver [Flow] which contains the [Event]
     * @param handler that will handle the fired [Event]
     */
    protected infix fun <E : Event> Flow<E>.handledBy(handler: Handler<Unit>) =
        inStoreContext { this@handledBy handledBy handler }

    /**
     * Connects a [Flow] to a suspendable [execute] function.
     *
     * @receiver [Flow] which contains the [Event]
     * @param execute function that will handle the fired [Event]
     */
    protected infix fun <E : Event> Flow<E>.handledBy(execute: suspend (E) -> Unit) =
        inStoreContext { this@handledBy handledBy execute }

    companion object {
        private val activeFlows = atomic(0)
        private val activeJobs = atomic(0)

        /**
         * Count of active [Store.data]-Flows, can be used to detect memory-leaks
         */
        val ACTIVE_FLOWS get() = activeFlows.value

        /**
         * Count of active [Store.job]-Instances, can be used to detect memory-leaks
         */
        val ACTIVE_JOBS get() = activeJobs.value

        fun resetCounters() {
            activeFlows.value = 0
            activeJobs.value = 0
        }

        init {
            window.asDynamic().fritz2 = {}
            window.asDynamic().fritz2.active_jobs = { ACTIVE_JOBS }
            window.asDynamic().fritz2.active_flows = { ACTIVE_FLOWS }
        }
    }
}

/**
 * Convenience function to create a simple [Store] without any handlers, etc.
 *
 * @param initialData first current value of this [Store]
 * @param job Job to be used by the [Store]
 * @param id id of this store. Ids of derived [Store]s will be concatenated.
 */
fun <D> storeOf(initialData: D, job: Job, id: String = Id.next()): Store<D> =
    RootStore(initialData, job, id)

/**
 * Convenience function to create a simple [Store] without any handlers, etc.
 *
 * @param initialData first current value of this [Store]
 * @param job Job to be used by the [Store]
 * @param id id of this store. Ids of derived [Store]s will be concatenated.
 */
fun <D> WithJob.storeOf(initialData: D, job: Job = this.job, id: String = Id.next()): Store<D> =
    RootStore(initialData, job, id)

/**
 * Cancels this [Job] as soon as the given [parent] completes.
 *
 * The registration at [parent] is released again when this [Job] completes on its own. Otherwise, every finished
 * connection of a long-living [Store] (e.g. one made by `handledBy` inside a [RenderContext], which is cancelled on
 * each re-rendering) would leave its completion handler behind on the [Store]'s job:
 * ```
 * store.job ── handler 1 (connection already cancelled)
 *           ── handler 2 (connection already cancelled)
 *           ── …
 * ```
 */
private fun Job.cancelWhenCompleted(parent: Job): Unit {
    val registration: DisposableHandle = parent.invokeOnCompletion { this.cancel() }
    invokeOnCompletion { registration.dispose() }
}
