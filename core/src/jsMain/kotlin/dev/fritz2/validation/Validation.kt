@file:Suppress("unused")

package dev.fritz2.validation

import dev.fritz2.core.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*

/**
 * A [ValidatingStore] is a [Store] that validates its current state and keeps the result as observable state.
 *
 * It offers exactly two things on top of a [Store]:
 * - [messages]: the result of the latest validation as [StateFlow]. Late subscribers receive the current list
 * immediately, and [StateFlow.value] offers a synchronous view, e.g. to decide inside a DOM event handler.
 * - [validate]: an [EmittingHandler] that validates the *current* state with the given metadata inside the update
 * queue of the store, publishes the result to [messages] and emits it as event.
 *
 * Contract for every implementation: [messages] and [validate] are based on the **same** [Validation], and
 * [messages] always holds the result of the latest validation, automatic or explicit. [validate] emits only the
 * results of *explicit* runs, so `validate.filter { it.valid } handledBy save` reacts to requests only and not to
 * every valid change of the state.
 *
 * Use one of the [validatingStoreOf] factories to create an instance. By default, the created store validates its
 * initial state and every following change of its state (and of its metadata, if a [Flow] is provided). Use a
 * [ValidationTrigger] to customize this, e.g. [skipInitialState] to restore the behaviour of the former
 * class-based store:
 * ```kotlin
 * render {
 *     // uses the job of the RenderContext
 *     val person: ValidatingStore<Person, Unit, Message> = validatingStoreOf(Person(), Person.validate)
 *     person.messages.renderEach { message -> p { +message.text } }
 * }
 * ```
 *
 * If you need to extend the created store with custom handlers, use Kotlin's delegation. As `handledBy` is not part
 * of the [Store] interface, create a [WithJob]-context for the job of the store explicitly:
 * ```kotlin
 * object PersonStore : ValidatingStore<Person, Unit, Message> by validatingStoreOf(
 *     Person(), Person.validate, Job()
 * ) {
 *     val save: Handler<Unit> = handle { person -> PersonListStore.add(person); Person() }
 *
 *     init {
 *         // save only, if an explicit validation succeeds
 *         WithJob(job).run { validate.filter { messages -> messages.valid }.map { } handledBy save }
 *     }
 * }
 *
 * render {
 *     button { clicks handledBy PersonStore.validate }
 * }
 * ```
 *
 * If you need full control (e.g. overriding [RootStore.errorHandler]), implement the interface yourself:
 * ```kotlin
 * class MyValidatingStore<D, T, M>(
 *     initialData: D,
 *     validation: Validation<D, T, M>,
 *     metadata: Flow<T>,
 *     job: Job,
 *     id: String = Id.next(),
 * ) : RootStore<D>(initialData, job, id), ValidatingStore<D, T, M> {
 *     private val latest: MutableStateFlow<List<M>> = MutableStateFlow(emptyList())
 *
 *     override val messages: StateFlow<List<M>> = latest.asStateFlow()
 *
 *     override val validate: EmittingHandler<T, List<M>> = handleOnlyEmit { state, meta ->
 *         validation(state, meta).also { result -> latest.value = result; emit(result) }
 *     }
 *
 *     // automatic validations update `messages` only and must not emit on `validate`
 *     private val validateAutomatically: Handler<T> = handle { state, meta ->
 *         latest.value = validation(state, meta)
 *         state
 *     }
 *
 *     init {
 *         combine(data, metadata) { _, meta -> meta } handledBy validateAutomatically
 *     }
 * }
 * ```
 */
interface ValidatingStore<D, T, M> : Store<D> {

    /**
     * Result of the latest validation of the current state, automatic or explicit.
     *
     * Late subscribers receive the current list immediately. Use [StateFlow.value] for a synchronous check, e.g.
     * `if (store.messages.value.valid) …` inside a DOM event handler. Always render messages from here, never from
     * [validate], which misses automatic validations:
     * ```kotlin
     * store.messages.renderEach { message -> li { +message.text } }
     * ```
     *
     * The latest *finished* validation wins. The automatic validation of the initial state starts asynchronously, so
     * an explicit [validate] right after creating the store may be overwritten by it. With the same metadata both
     * results are equal; if the start needs other metadata, pass them by the trigger, e.g.
     * `ValidationTrigger.onEachChange(progressStore.data)`, instead of validating explicitly.
     */
    val messages: StateFlow<List<M>>

    /**
     * Validates the current state with the given metadata, updates [messages] and emits the result.
     *
     * Only explicit runs are emitted; an automatic validation (e.g. by a [ValidationTrigger]) updates [messages]
     * without emitting.
     *
     * Runs inside the update queue of the store, so the result always belongs to the state it was computed from:
     * ```kotlin
     * clicks.map { Progress.Address } handledBy store.validate
     * store.validate.filter { it.valid }.map { } handledBy store.save
     * ```
     */
    val validate: EmittingHandler<T, List<M>>
}

/**
 * A [ValidationTrigger] decides, when a [ValidatingStore] created by [validatingStoreOf] validates automatically and
 * with which metadata.
 *
 * It maps the data [Flow] of the store to a [Flow] of metadata; each value on that [Flow] starts a validation of the
 * current state. The standard cases are offered by the factories in the companion object, custom strategies can be
 * written as lambda:
 * ```kotlin
 * ValidationTrigger.onEachChange(Unit)                       // validate initial state and every change
 * ValidationTrigger.onEachChange(progressStore.data)          // ... and every change of the metadata
 * ValidationTrigger.onEachChange(Unit).skipInitialState()     // behaviour of the former class-based store
 * ValidationTrigger { data -> data.debounce(300.milliseconds).map { } } // custom strategy
 * ```
 */
fun interface ValidationTrigger<in D, out T> {

    /**
     * Creates the [Flow] of metadata which triggers the validation from the data [Flow] of the store.
     *
     * Each value emitted by the returned [Flow] starts one validation of the *current* state with this value
     * as metadata.
     */
    fun of(data: Flow<D>): Flow<T>

    companion object {
        /**
         * Validates the initial state and every change of the state with fixed [metadata].
         *
         * ```kotlin
         * validatingStoreOf(person, Person.validate, ValidationTrigger.onEachChange(Progress.Address))
         * ```
         */
        fun <T> onEachChange(metadata: T): ValidationTrigger<Any?, T> =
            ValidationTrigger { data -> data.map { metadata } }

        /**
         * Validates the initial state, every change of the state and every change of the [metadata].
         *
         * Both flows are combined, so a metadata [Flow] without replay works as well; the validation starts as soon
         * as both flows have provided a value:
         * ```kotlin
         * validatingStoreOf(person, Person.validate, ValidationTrigger.onEachChange(progressStore.data))
         * ```
         */
        fun <T> onEachChange(metadata: Flow<T>): ValidationTrigger<Any?, T> =
            ValidationTrigger { data -> combine(data, metadata) { _, meta -> meta } }
    }
}

/**
 * Skips the validation of the initial state, which restores the behaviour of the former class-based
 * `ValidatingStore` (now [LegacyValidatingStore]).
 *
 * ```kotlin
 * validatingStoreOf(person, Person.validate, ValidationTrigger.onEachChange(Unit).skipInitialState())
 * ```
 *
 * Nothing is validated until the state changes for the first time. This also holds for a metadata [Flow]: new
 * metadata do not trigger a validation as long as the state is untouched, so an untouched form stays quiet:
 * ```kotlin
 * val store: ValidatingStore<Person, Progress, Message> = validatingStoreOf(
 *     person, Person.validate, ValidationTrigger.onEachChange(progressStore.data).skipInitialState()
 * )
 * progressStore.update(Progress.Address) // no validation, the state is untouched
 * // after the first change of the state, every change of the state or the metadata validates
 * ```
 */
fun <D, T> ValidationTrigger<D, T>.skipInitialState(): ValidationTrigger<D, T> =
    ValidationTrigger { data -> this.of(data.drop(1)) }

/**
 * Default implementation of [ValidatingStore] used by all [validatingStoreOf] factories.
 */
private class DefaultValidatingStore<D, T, M>(
    initialData: D,
    private val validation: Validation<D, T, M>,
    trigger: ValidationTrigger<D, T>,
    job: Job,
    override val id: String,
) : RootStore<D>(initialData, job, id), ValidatingStore<D, T, M> {

    private val latest: MutableStateFlow<List<M>> = MutableStateFlow(emptyList())

    override val messages: StateFlow<List<M>> = latest.asStateFlow()

    override val validate: EmittingHandler<T, List<M>> = handleOnlyEmit { state, meta ->
        validation(state, meta).also { result ->
            latest.value = result
            emit(result)
        }
    }

    /**
     * Automatic validation: updates [messages] only and does not emit on [validate], so subscribers of [validate]
     * only react to explicit requests.
     */
    private val validateAutomatically: Handler<T> = handle { state, meta ->
        latest.value = validation(state, meta)
        state
    }

    init {
        trigger.of(data) handledBy validateAutomatically
    }
}

/**
 * Creates a [ValidatingStore], which validates automatically as defined by the given [trigger].
 *
 * ```kotlin
 * val store: ValidatingStore<Person, Unit, Message> =
 *     validatingStoreOf(Person(), Person.validate, ValidationTrigger.onEachChange(Unit).skipInitialState(), job)
 * ```
 *
 * @param initialData first current value of this [Store]
 * @param validation [Validation] used by [ValidatingStore.messages] and [ValidatingStore.validate]
 * @param trigger defines when the automatic validation runs and with which metadata
 * @param job Job to be used by the [Store], it defines how long the [Store] lives. Inside a [WithJob]-context like a
 *   [RenderContext], use the overload on [WithJob], which takes the job of the context.
 * @param id id of this [Store]. Ids of [SubStore]s will be concatenated.
 */
fun <D, T, M> validatingStoreOf(
    initialData: D,
    validation: Validation<D, T, M>,
    trigger: ValidationTrigger<D, T>,
    job: Job,
    id: String = Id.next(),
): ValidatingStore<D, T, M> = DefaultValidatingStore(initialData, validation, trigger, job, id)

/**
 * Creates a [ValidatingStore], which validates its initial state and every change with static [metadata].
 *
 * ```kotlin
 * val store: ValidatingStore<Person, Progress, Message> =
 *     validatingStoreOf(Person(), Person.validate, Progress.Address, job)
 * ```
 *
 * @param initialData first current value of this [Store]
 * @param validation [Validation] used by [ValidatingStore.messages] and [ValidatingStore.validate]
 * @param metadata metadata used by the automatic validation
 * @param job Job to be used by the [Store], it defines how long the [Store] lives. Inside a [WithJob]-context like a
 *   [RenderContext], use the overload on [WithJob], which takes the job of the context.
 * @param id id of this [Store]. Ids of [SubStore]s will be concatenated.
 */
fun <D, T, M> validatingStoreOf(
    initialData: D,
    validation: Validation<D, T, M>,
    metadata: T,
    job: Job,
    id: String = Id.next(),
): ValidatingStore<D, T, M> =
    validatingStoreOf(initialData, validation, ValidationTrigger.onEachChange(metadata), job, id)

/**
 * Creates a [ValidatingStore], which validates its initial state, every change of its state and every change
 * of the reactive [metadata].
 *
 * ```kotlin
 * val progress: Store<Progress> = storeOf(Progress.Core, job)
 * val store: ValidatingStore<Person, Progress, Message> =
 *     validatingStoreOf(Person(), Person.validate, progress.data, job)
 * ```
 *
 * @param initialData first current value of this [Store]
 * @param validation [Validation] used by [ValidatingStore.messages] and [ValidatingStore.validate]
 * @param metadata [Flow] of metadata; each new value triggers a validation
 * @param job Job to be used by the [Store], it defines how long the [Store] lives. Inside a [WithJob]-context like a
 *   [RenderContext], use the overload on [WithJob], which takes the job of the context.
 * @param id id of this [Store]. Ids of [SubStore]s will be concatenated.
 */
fun <D, T, M> validatingStoreOf(
    initialData: D,
    validation: Validation<D, T, M>,
    metadata: Flow<T>,
    job: Job,
    id: String = Id.next(),
): ValidatingStore<D, T, M> =
    validatingStoreOf(initialData, validation, ValidationTrigger.onEachChange(metadata), job, id)

/**
 * Creates a [ValidatingStore] without metadata, which validates its initial state and every change.
 *
 * ```kotlin
 * val store: ValidatingStore<Person, Unit, Message> = validatingStoreOf(Person(), Person.validate, job)
 * ```
 *
 * @param initialData first current value of this [Store]
 * @param validation [Validation] used by [ValidatingStore.messages] and [ValidatingStore.validate]
 * @param job Job to be used by the [Store], it defines how long the [Store] lives. Inside a [WithJob]-context like a
 *   [RenderContext], use the overload on [WithJob], which takes the job of the context.
 * @param id id of this [Store]. Ids of [SubStore]s will be concatenated.
 */
fun <D, M> validatingStoreOf(
    initialData: D,
    validation: Validation<D, Unit, M>,
    job: Job,
    id: String = Id.next(),
): ValidatingStore<D, Unit, M> =
    validatingStoreOf(initialData, validation, ValidationTrigger.onEachChange(Unit), job, id)

/**
 * Creates a [ValidatingStore] bound to the job of this context, which validates as defined by the [trigger].
 *
 * @see validatingStoreOf
 */
fun <D, T, M> WithJob.validatingStoreOf(
    initialData: D,
    validation: Validation<D, T, M>,
    trigger: ValidationTrigger<D, T>,
    id: String = Id.next(),
): ValidatingStore<D, T, M> = DefaultValidatingStore(initialData, validation, trigger, job, id)

/**
 * Creates a [ValidatingStore] bound to the job of this context, which validates its initial state and every
 * change with static [metadata].
 *
 * @see validatingStoreOf
 */
fun <D, T, M> WithJob.validatingStoreOf(
    initialData: D,
    validation: Validation<D, T, M>,
    metadata: T,
    id: String = Id.next(),
): ValidatingStore<D, T, M> =
    DefaultValidatingStore(initialData, validation, ValidationTrigger.onEachChange(metadata), job, id)

/**
 * Creates a [ValidatingStore] bound to the job of this context, which validates its initial state, every change
 * of its state and every change of the reactive [metadata].
 *
 * @see validatingStoreOf
 */
fun <D, T, M> WithJob.validatingStoreOf(
    initialData: D,
    validation: Validation<D, T, M>,
    metadata: Flow<T>,
    id: String = Id.next(),
): ValidatingStore<D, T, M> =
    DefaultValidatingStore(initialData, validation, ValidationTrigger.onEachChange(metadata), job, id)

/**
 * Creates a [ValidatingStore] without metadata bound to the job of this context, which validates its initial
 * state and every change.
 *
 * @see validatingStoreOf
 */
fun <D, M> WithJob.validatingStoreOf(
    initialData: D,
    validation: Validation<D, Unit, M>,
    id: String = Id.next(),
): ValidatingStore<D, Unit, M> =
    DefaultValidatingStore(initialData, validation, ValidationTrigger.onEachChange(Unit), job, id)

private const val STORE_OF_DEPRECATION: String =
    "Use `validatingStoreOf`. This factory keeps the former behaviour and does not validate the initial state; " +
            "the replacement keeps this by `skipInitialState()`. Remove it to validate the initial state as well. " +
            "This factory will be removed in the next major version."

/**
 * Former factory for a validating store, which does **not** validate its initial state.
 *
 * Kept for compatibility: it returns the new [ValidatingStore] with the former behaviour.
 */
@Deprecated(
    STORE_OF_DEPRECATION,
    ReplaceWith(
        "validatingStoreOf(initialData, validation, ValidationTrigger.onEachChange(metadataDefault).skipInitialState(), job, id)",
        "dev.fritz2.validation.validatingStoreOf",
        "dev.fritz2.validation.ValidationTrigger",
        "dev.fritz2.validation.skipInitialState",
    )
)
fun <D, T, M> storeOf(
    initialData: D,
    validation: Validation<D, T, M>,
    metadataDefault: T,
    job: Job = Job(),
    id: String = Id.next(),
): ValidatingStore<D, T, M> = validatingStoreOf(
    initialData, validation, ValidationTrigger.onEachChange(metadataDefault).skipInitialState(), job, id
)

/**
 * Former factory for a validating store without metadata, which does **not** validate its initial state.
 *
 * Kept for compatibility: it returns the new [ValidatingStore] with the former behaviour.
 */
@Deprecated(
    STORE_OF_DEPRECATION,
    ReplaceWith(
        "validatingStoreOf(initialData, validation, ValidationTrigger.onEachChange(Unit).skipInitialState(), job, id)",
        "dev.fritz2.validation.validatingStoreOf",
        "dev.fritz2.validation.ValidationTrigger",
        "dev.fritz2.validation.skipInitialState",
    )
)
fun <D, M> storeOf(
    initialData: D,
    validation: Validation<D, Unit, M>,
    job: Job,
    id: String = Id.next(),
): ValidatingStore<D, Unit, M> = validatingStoreOf(
    initialData, validation, ValidationTrigger.onEachChange(Unit).skipInitialState(), job, id
)

/**
 * Former factory for a validating store, which does **not** validate its initial state.
 *
 * Kept for compatibility: it returns the new [ValidatingStore] with the former behaviour.
 */
@Deprecated(
    STORE_OF_DEPRECATION,
    ReplaceWith(
        "validatingStoreOf(initialData, validation, ValidationTrigger.onEachChange(metadataDefault).skipInitialState(), job, id)",
        "dev.fritz2.validation.validatingStoreOf",
        "dev.fritz2.validation.ValidationTrigger",
        "dev.fritz2.validation.skipInitialState",
    )
)
fun <D, T, M> WithJob.storeOf(
    initialData: D,
    validation: Validation<D, T, M>,
    metadataDefault: T,
    job: Job = this.job,
    id: String = Id.next(),
): ValidatingStore<D, T, M> = DefaultValidatingStore(
    initialData, validation, ValidationTrigger.onEachChange(metadataDefault).skipInitialState(), job, id
)

/**
 * Former factory for a validating store without metadata, which does **not** validate its initial state.
 *
 * Kept for compatibility: it returns the new [ValidatingStore] with the former behaviour.
 */
@Deprecated(
    STORE_OF_DEPRECATION,
    ReplaceWith(
        "validatingStoreOf(initialData, validation, ValidationTrigger.onEachChange(Unit).skipInitialState(), job, id)",
        "dev.fritz2.validation.validatingStoreOf",
        "dev.fritz2.validation.ValidationTrigger",
        "dev.fritz2.validation.skipInitialState",
    )
)
fun <D, M> WithJob.storeOf(
    initialData: D,
    validation: Validation<D, Unit, M>,
    job: Job = this.job,
    id: String = Id.next(),
): ValidatingStore<D, Unit, M> = DefaultValidatingStore(
    initialData, validation, ValidationTrigger.onEachChange(Unit).skipInitialState(), job, id
)

/**
 * Checks if a [Flow] of a [List] of [ValidationMessage]s is valid.
 */
val <M : ValidationMessage> Flow<List<M>>.valid: Flow<Boolean>
    get() = this.map { it.valid }

/**
 * Finds the [Flow] of all messages of the root store of this [Store], if it is a [ValidatingStore] or a
 * [LegacyValidatingStore].
 */
@Suppress("DEPRECATION")
private fun Store<*>.rootMessages(): Flow<List<*>>? {
    var store: Store<*> = this
    while (store is SubStore<*, *>) {
        store = store.parent
    }
    return when (store) {
        is ValidatingStore<*, *, *> -> store.messages
        is LegacyValidatingStore<*, *, *> -> store.messages
        else -> null
    }
}

/**
 * Finds all corresponding [ValidationMessage]s to this [Store] which satisfy the [filterPredicate]-expression.
 *
 * Works with [ValidatingStore]s as well as with [LegacyValidatingStore]s.
 *
 * Be aware that the  filtering is based upon the correct usage of [Store.path]'s field. This can be reliably achieved
 * by using [dev.fritz2.core.Inspector]s and their mappings for creating the correct path values.
 *
 * @param filterPredicate expression to filter messages.
 */
fun <M : ValidationMessage> Store<*>.messages(filterPredicate: (M) -> Boolean): Flow<List<M>>? =
    rootMessages()?.let { messages ->
        if (this is SubStore<*, *>) messages.map { it.unsafeCast<List<M>>().filter(filterPredicate) }
        else messages.map { it.unsafeCast<List<M>>() }
    }

/**
 * Finds all exactly corresponding [ValidationMessage]s to this [Store], which means all messages, which have exactly
 * the same path as the [Store].
 *
 * Be aware that the  filtering is based upon the correct usage of [Store.path]'s field. This can be reliably achieved
 * by using [dev.fritz2.core.Inspector]s and their mappings for creating the correct path values.
 */
fun <M : ValidationMessage> Store<*>.messages(): Flow<List<M>>? = messages { message -> message.path == path }

/**
 * Finds all corresponding [ValidationMessage]s to this [Store], which means all messages, that fit exactly with their
 * path or which are sub-elements of this [Store]s data model.
 *
 * Consider the following example:
 * ```
 * Store path = ".person.address"
 *
 * // included
 * ".person.address"
 * ".person.address.street"
 * ".person.address.city"
 * ".person.address.coordinates.altitude"
 *
 * // not included
 * - ".person.addresses"
 * - ".person.other"
 * ```
 *
 * Be aware that the  filtering is based upon the correct usage of [Store.path]'s field. This can be reliably achieved
 * by using [dev.fritz2.core.Inspector]s and their mappings for creating the correct path values.
 */
fun <M : ValidationMessage> Store<*>.messagesOfSubModel(): Flow<List<M>>? = messages { message ->
    message.path == path || message.path.startsWith("$path.")
}
