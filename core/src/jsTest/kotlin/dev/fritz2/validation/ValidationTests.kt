@file:Suppress("DEPRECATION")

package dev.fritz2.validation

import dev.fritz2.core.Handler
import dev.fritz2.core.Id
import dev.fritz2.core.lensOf
import dev.fritz2.core.WithJob
import dev.fritz2.core.Store
import dev.fritz2.core.render
import dev.fritz2.core.storeOf
import dev.fritz2.runTest
import dev.fritz2.validation.test.*
import kotlinx.browser.document
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import org.w3c.dom.HTMLDivElement
import org.w3c.dom.HTMLSpanElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

private data class Person(val name: String) {
    companion object {
        val nameLens = lensOf("name", Person::name) { p, v -> p.copy(name = v) }

        val validateUnit: Validation<Person, Unit, Message> = validation { inspector ->
            add(Message(".name", "Data: ${inspector.data.name}"))
        }

        val validate: Validation<Person, Int, Message> = validation { inspector, meta ->
            add(Message(".name", "Data: ${inspector.data.name}; Meta: $meta"))
        }
    }
}

/**
 * Renders the texts of the given messages into a new `div` and returns its id.
 *
 * ```
 * val id = renderTexts(store.messages)   // <div id="…">Data: Chris; Meta: 0</div>
 * ```
 */
private fun renderTexts(messages: Flow<List<Message>>): String = Id.next().also { id ->
    render {
        div(id = id) {
            messages.map { ms -> ms.joinToString { it.text } }.renderText(into = this)
        }
    }
}

private val failingOnBoom: Validation<Person, Unit, Message> = validation { inspector ->
    if (inspector.data.name == "boom") throw IllegalStateException("boom")
    add(Message(".name", "Data: ${inspector.data.name}"))
}

private fun textOf(id: String): String? = (document.getElementById(id) as HTMLDivElement).textContent

/**
 * Creates the stores by the top-level factories, outside of any `WithJob` context, so overload resolution cannot pick
 * the `WithJob` variants.
 *
 * ```
 * TopLevel.withFlow(meta.data)   // validatingStoreOf(initialData, validation, metadata: Flow<T>, job)
 * ```
 */
private object TopLevel {
    fun withMetadata(job: Job): ValidatingStore<Person, Int, Message> =
        validatingStoreOf(Person("Chris"), Person.validate, 42, job)

    fun withFlow(metadata: Flow<Int>, job: Job): ValidatingStore<Person, Int, Message> =
        validatingStoreOf(Person("Chris"), Person.validate, metadata, job)

    fun withTrigger(job: Job): ValidatingStore<Person, Int, Message> =
        validatingStoreOf(Person("Chris"), Person.validate, ValidationTrigger.onEachChange(42), job)

    fun withoutMetadata(job: Job): ValidatingStore<Person, Unit, Message> =
        validatingStoreOf(Person("Chris"), Person.validateUnit, job)

    fun withId(job: Job): ValidatingStore<Person, Unit, Message> =
        validatingStoreOf(Person("Chris"), Person.validateUnit, job, id = "person")

    fun deprecatedWithMetadata(job: Job): ValidatingStore<Person, Int, Message> =
        storeOf(Person("Chris"), Person.validate, 42, job)

    fun deprecatedWithoutMetadata(job: Job): ValidatingStore<Person, Unit, Message> =
        storeOf(Person("Chris"), Person.validateUnit, job)
}

/**
 * The recipe of the documentation: a delegating object connects its flows by `WithJob(job)`. Declared outside of any
 * test, so no `WithJob` of `runTest` can help out.
 *
 * ```
 * class SavingStore(…) : ValidatingStore<…> by validatingStoreOf(…) { init { WithJob(job).run { … } } }
 * ```
 */
private class SavingStore(parent: Job, private val saved: Store<String>) :
    ValidatingStore<Person, Unit, Message> by validatingStoreOf(Person("Chris"), Person.validateUnit, parent) {

    val save: Handler<Unit> = handle { person -> saved.update(person.name); person }

    init {
        WithJob(job).run { validate.filter { messages -> messages.isNotEmpty() }.map { } handledBy save }
    }
}

class ValidatingStoreFactoryTests {

    @Test
    fun staticMetadataValidatesInitialState() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validate, 42)
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("Data: Chris; Meta: 42", textOf(id))
    }

    @Test
    fun staticMetadataValidatesEachChange() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validate, 42)
        val id = renderTexts(sut.messages)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 42", textOf(id))
    }

    @Test
    fun withoutMetadataValidatesInitialState() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validateUnit)
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("Data: Chris", textOf(id))
    }

    @Test
    fun topLevelWithMetadataValidatesInitialState() = runTest {
        val sut = TopLevel.withMetadata(Job())
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("Data: Chris; Meta: 42", textOf(id))
    }

    @Test
    fun topLevelWithFlowValidatesWithLatestMetadata() = runTest {
        val meta = storeOf(0)
        val sut = TopLevel.withFlow(meta.data, Job())
        val id = renderTexts(sut.messages)

        meta.update(42)
        delay(100.milliseconds)

        assertEquals("Data: Chris; Meta: 42", textOf(id))
    }

    @Test
    fun topLevelWithTriggerValidatesInitialState() = runTest {
        val sut = TopLevel.withTrigger(Job())
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("Data: Chris; Meta: 42", textOf(id))
    }

    @Test
    fun topLevelWithoutMetadataValidatesInitialState() = runTest {
        val sut = TopLevel.withoutMetadata(Job())
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("Data: Chris", textOf(id))
    }

    @Test
    fun topLevelFactoryKeepsId() = runTest {
        val sut = TopLevel.withId(Job())

        val result = sut.id

        assertEquals("person", result)
    }

    @Test
    fun withJobFactoryKeepsId() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validateUnit, id = "person")

        val result = sut.id

        assertEquals("person", result)
    }

    @Test
    fun flowMetadataRevalidatesOnMetadataChange() = runTest {
        val meta = storeOf(0)
        val sut = validatingStoreOf(Person("Chris"), Person.validate, meta.data)
        val id = renderTexts(sut.messages)

        meta.update(42)
        delay(100.milliseconds)

        assertEquals("Data: Chris; Meta: 42", textOf(id))
    }

    @Test
    fun flowMetadataUsesLatestMetadataOnDataChange() = runTest {
        val meta = storeOf(0)
        val sut = validatingStoreOf(Person("Chris"), Person.validate, meta.data)
        val id = renderTexts(sut.messages)
        meta.update(42)
        delay(100.milliseconds)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 42", textOf(id))
    }

    @Test
    fun flowMetadataWithoutReplayStillValidatesOnDataChange() = runTest {
        val meta = MutableSharedFlow<Int>()
        val sut = validatingStoreOf(Person("Chris"), Person.validate, meta)
        val id = renderTexts(sut.messages)
        delay(100.milliseconds)
        meta.emit(1)
        delay(100.milliseconds)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 1", textOf(id))
    }

    @Test
    fun lateSubscriberReceivesCurrentMessages() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validateUnit)
        delay(100.milliseconds)

        val id = renderTexts(sut.messages)
        delay(100.milliseconds)

        assertEquals("Data: Chris", textOf(id))
    }

    @Test
    fun messagesValueOffersSynchronousResult() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validateUnit)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals(listOf("Data: Fritz"), sut.messages.value.map { it.text })
    }

    @Test
    fun explicitValidateUpdatesMessages() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validate, 0)
        val id = renderTexts(sut.messages)
        delay(100.milliseconds)

        sut.validate(42)
        delay(100.milliseconds)

        assertEquals("Data: Chris; Meta: 42", textOf(id))
    }

    @Test
    fun validateEmitsResultAsEvent() = runTest {
        val saved = storeOf("")
        val sut = object : ValidatingStore<Person, Unit, Message> by validatingStoreOf(
            Person("Chris"), Person.validateUnit, job
        ) {
            val save: Handler<Unit> = handle { person -> saved.update(person.name); person }

            init {
                validate.filter { messages -> messages.isNotEmpty() }.map { } handledBy save
            }
        }

        sut.validate(Unit)
        delay(100.milliseconds)

        assertEquals("Chris", saved.current)
    }

    @Test
    fun validateEmitsResultOfExplicitRun() = runTest {
        val emitted = storeOf("")
        val sut = validatingStoreOf(Person("Chris"), Person.validate, 0)
        sut.validate.map { messages -> messages.joinToString { it.text } } handledBy emitted.update
        delay(100.milliseconds)

        sut.validate(42)
        delay(100.milliseconds)

        assertEquals("Data: Chris; Meta: 42", emitted.current)
    }

    @Test
    fun delegatingObjectCanWireValidateItself() = runTest {
        val saved = storeOf("")
        val sut = SavingStore(Job(), saved)

        sut.validate(Unit)
        delay(100.milliseconds)

        assertEquals("Chris", saved.current)
    }

    @Test
    fun nextAutomaticValidationReplacesExplicitResult() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validate, 0)
        val id = renderTexts(sut.messages)
        delay(100.milliseconds)
        sut.validate(42)
        delay(100.milliseconds)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 0", textOf(id))
    }

    @Test
    fun failingValidationKeepsFormerMessages() = runTest {
        val sut = validatingStoreOf(Person("Chris"), failingOnBoom)
        val id = renderTexts(sut.messages)
        delay(100.milliseconds)

        sut.update(Person("boom"))
        delay(100.milliseconds)

        assertEquals("Data: Chris", textOf(id))
    }

    @Test
    fun storeKeepsValidatingAfterFailingValidation() = runTest {
        val sut = validatingStoreOf(Person("Chris"), failingOnBoom)
        val id = renderTexts(sut.messages)
        sut.update(Person("boom"))
        delay(100.milliseconds)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz", textOf(id))
    }

    @Test
    fun automaticValidationDoesNotEmitOnValidate() = runTest {
        val emitted = storeOf(0)
        val sut = validatingStoreOf(Person("Chris"), Person.validateUnit)
        sut.validate.map { emitted.current + 1 } handledBy emitted.update

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals(0, emitted.current)
    }

    @Test
    fun messagesExtensionWorksOnSubStores() = runTest {
        val sut = validatingStoreOf(Person("Chris"), Person.validateUnit)
        val id = renderTexts(sut.map(Person.nameLens).messages<Message>()!!)

        delay(100.milliseconds)

        assertEquals("Data: Chris", textOf(id))
    }
}

class ValidationTriggerTests {

    @Test
    fun skipInitialStateDoesNotValidateInitialState() = runTest {
        val sut = validatingStoreOf(
            Person("Chris"), Person.validate, ValidationTrigger.onEachChange(42).skipInitialState()
        )
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("", textOf(id))
    }

    @Test
    fun skipInitialStateValidatesFollowingChanges() = runTest {
        val sut = validatingStoreOf(
            Person("Chris"), Person.validate, ValidationTrigger.onEachChange(42).skipInitialState()
        )
        val id = renderTexts(sut.messages)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 42", textOf(id))
    }

    @Test
    fun skipInitialStateWithFlowIgnoresMetadataBeforeFirstChange() = runTest {
        val meta = storeOf(0)
        val sut = validatingStoreOf(
            Person("Chris"), Person.validate, ValidationTrigger.onEachChange(meta.data).skipInitialState()
        )
        val id = renderTexts(sut.messages)

        meta.update(42)
        delay(100.milliseconds)

        assertEquals("", textOf(id))
    }

    @Test
    fun skipInitialStateWithFlowUsesLatestMetadataOnFirstChange() = runTest {
        val meta = storeOf(0)
        val sut = validatingStoreOf(
            Person("Chris"), Person.validate, ValidationTrigger.onEachChange(meta.data).skipInitialState()
        )
        val id = renderTexts(sut.messages)
        meta.update(42)
        delay(100.milliseconds)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 42", textOf(id))
    }

    @Test
    fun customTriggerCanGateValidation() = runTest {
        val gate = storeOf(false)
        val sut = validatingStoreOf(
            Person("Chris"), Person.validate,
            ValidationTrigger { data -> gate.data.dropWhile { !it }.flatMapLatest { data.map { 42 } } }
        )
        val id = renderTexts(sut.messages)
        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        gate.update(true)
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 42", textOf(id))
    }
}

class DeprecatedStoreOfTests {

    @Test
    fun deprecatedStoreOfDoesNotValidateInitialState() = runTest {
        val sut: ValidatingStore<Person, Unit, Message> = storeOf(Person("Chris"), validation = Person.validateUnit)
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("", textOf(id))
    }

    @Test
    fun deprecatedStoreOfValidatesChanges() = runTest {
        val sut: ValidatingStore<Person, Int, Message> = storeOf(Person("Chris"), Person.validate, 42)
        val id = renderTexts(sut.messages)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 42", textOf(id))
    }

    @Test
    fun deprecatedTopLevelWithMetadataDoesNotValidateInitialState() = runTest {
        val sut = TopLevel.deprecatedWithMetadata(Job())
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("", textOf(id))
    }

    @Test
    fun deprecatedTopLevelWithMetadataValidatesChanges() = runTest {
        val sut = TopLevel.deprecatedWithMetadata(Job())
        val id = renderTexts(sut.messages)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz; Meta: 42", textOf(id))
    }

    @Test
    fun deprecatedTopLevelWithoutMetadataDoesNotValidateInitialState() = runTest {
        val sut = TopLevel.deprecatedWithoutMetadata(Job())
        val id = renderTexts(sut.messages)

        delay(100.milliseconds)

        assertEquals("", textOf(id))
    }

    @Test
    fun deprecatedTopLevelWithoutMetadataValidatesChanges() = runTest {
        val sut = TopLevel.deprecatedWithoutMetadata(Job())
        val id = renderTexts(sut.messages)

        sut.update(Person("Fritz"))
        delay(100.milliseconds)

        assertEquals("Data: Fritz", textOf(id))
    }

    @Test
    fun legacyManualValidateReachesMessagesExtension() = runTest {
        val sut = object : LegacyValidatingStore<Person, Unit, Message>(
            Person("Chris"), Person.validateUnit, Unit, job, validateAfterUpdate = false
        ) {
            val save: Handler<Unit> = handle { p -> validate(p); p }
        }
        val id = renderTexts(sut.map(Person.nameLens).messages<Message>()!!)

        sut.save(Unit)
        delay(100.milliseconds)

        assertEquals("Data: Chris", textOf(id))
    }
}

class ValidationJSTests {

    @Test
    fun testValidation() = runTest {

        val carName = "ok"
        val c1 = Car("car1", Color(-1, -1, -1))
        val c2 = Car("car2", Color(256, 256, 256))
        val c3 = Car("car3", Color(256, -1, 120))

        val store: ValidatingStore<Car, Unit, Message> =
            storeOf(Car(carName, Color(120, 120, 120)), validation = Car.validator)

        val idData = "data-${Id.next()}"
        val idMessages = "messages-${Id.next()}"

        render {
            div {
                div(id = idData) {
                    store.data.map { it.name }.renderText()
                }
                div(id = idMessages) {
                    store.messages.renderEach(Message::text, into = this) {
                        p {
                            +it.text
                        }
                    }
                }
            }
        }

        delay(100.milliseconds)
        val divData = document.getElementById(idData) as HTMLDivElement
        val divMessages = document.getElementById(idMessages) as HTMLDivElement

        assertEquals(carName, divData.textContent, "initial car name is wrong")
        assertEquals(0, divMessages.childElementCount, "there are messages")

        store.update(c1)
        delay(100.milliseconds)

        assertEquals(c1.name, divData.innerText, "c1: car name has not changed")
        assertEquals(3, divMessages.childElementCount, "c1: there is not 3 message")
        assertEquals(
            colorValuesAreTooLow,
            divMessages.firstElementChild?.textContent,
            "c1: there is not a expected message"
        )

        store.update(c2)
        delay(100.milliseconds)

        assertEquals(c2.name, divData.innerText, "c2: car name has changed")
        assertEquals(3, divMessages.childElementCount, "c2: there is not 3 message")
        assertEquals(
            colorValuesAreTooHigh,
            divMessages.firstElementChild?.textContent,
            "c2: there is not expected message"
        )

        store.update(c3)
        delay(100.milliseconds)

        assertEquals(c3.name, divData.innerText, "c3: car name has changed")
        assertEquals(2, divMessages.childElementCount, "c3: there is not 3 message")
    }

    @Test
    fun testValidationWithSubTreeFiltering() = runTest {

        val store: ValidatingStore<Car, Unit, Message> =
            storeOf(Car("car", Color(120, 120, 120)), validation = Car.validator)
        val colorStore = store.map(Car.colorLens)
        val rColorStore = colorStore.map(Color.rLens)
        val gColorStore = colorStore.map(Color.gLens)
        val bColorStore = colorStore.map(Color.bLens)

        val idData = "data-${Id.next()}"
        val idMessagesIntermediateLevel = "messages-${Id.next()}"
        val idPathIntermediateLevel = "messages-path-${Id.next()}"
        val idMessagesR = "messages-r-${Id.next()}"
        val idMessagesG = "messages-g-${Id.next()}"
        val idMessagesB = "messages-b-${Id.next()}"

        render {
            div {
                div(id = idData) {
                    colorStore.data.map { "${it.r}, ${it.g}, ${it.b}" }.renderText()
                }
                div(id = idMessagesIntermediateLevel) {
                    colorStore.messagesOfSubModel<Message>()?.renderEach(Message::path, into = this) {
                        p {
                            +it.text
                        }
                    }
                }
                div(id = idPathIntermediateLevel) {
                    colorStore.messagesOfSubModel<Message>()
                        ?.map { messages -> messages.all { it.path.startsWith(".color") } }
                        ?.renderText(into = this)
                }
                div(id = idMessagesR) {
                    rColorStore.messagesOfSubModel<Message>()?.renderEach(Message::path, into = this) {
                        p {
                            +it.path
                        }
                    }
                }
                div(id = idMessagesG) {
                    gColorStore.messagesOfSubModel<Message>()?.renderEach(Message::path, into = this) {
                        p {
                            +it.path
                        }
                    }
                }
                div(id = idMessagesB) {
                    bColorStore.messagesOfSubModel<Message>()?.renderEach(Message::path, into = this) {
                        p {
                            +it.path
                        }
                    }
                }
            }
        }

        // Test Intermediate Level (color-Field of Car)
        delay(100.milliseconds)
        val divData = document.getElementById(idData) as HTMLDivElement
        val divMessagesIntermediateLevel = document.getElementById(idMessagesIntermediateLevel) as HTMLDivElement
        val divPathIntermediateLevel = document.getElementById(idPathIntermediateLevel) as HTMLDivElement
        val divMessagesR = document.getElementById(idMessagesR) as HTMLDivElement
        val divMessagesG = document.getElementById(idMessagesG) as HTMLDivElement
        val divMessagesB = document.getElementById(idMessagesB) as HTMLDivElement

        assertEquals("120, 120, 120", divData.textContent, "initial car color is wrong")
        assertEquals(0, divMessagesIntermediateLevel.childElementCount, "there are messages")

        store.update(Car("car1", Color(-1, -1, -1)))
        delay(100.milliseconds)

        assertEquals("-1, -1, -1", divData.textContent, "c1: car color has not changed")
        assertEquals(3, divMessagesIntermediateLevel.childElementCount, "c1: there is not 3 message")
        assertEquals(
            colorValuesAreTooLow,
            divMessagesIntermediateLevel.firstElementChild?.textContent,
            "c1: there is not a expected message"
        )
        assertEquals("true", divPathIntermediateLevel.textContent, "paths start not all with .color")

        // Test Leave Nodes (fields of Color)
        assertEquals(1, divMessagesR.childElementCount, "r-Field error message not present")
        assertEquals(".color.r", divMessagesR.textContent)
        assertEquals(1, divMessagesG.childElementCount, "g-Field error message not present")
        assertEquals(".color.g", divMessagesG.textContent)
        assertEquals(1, divMessagesB.childElementCount, "b-Field error message not present")
        assertEquals(".color.b", divMessagesB.textContent)
    }

}

data class Bar(val foo: String, val foobar: String) {
    companion object {
        val fooLens = lensOf("foo", Bar::foo) { p, v -> p.copy(foo = v) }
        val foobarLens = lensOf("foobar", Bar::foobar) { p, v -> p.copy(foobar = v) }

        val validate: Validation<Bar, Unit, Message> = validation { inspector ->
            add(Message(inspector.path, "bar ist falsch"))
            add(Message(inspector.map(fooLens).path, "foo ist falsch"))
            add(Message(inspector.map(foobarLens).path, "foobar ist falsch"))
        }
    }
}

data class Foo(val foo: String, val foobar: String, val bar: Bar) {
    companion object {
        val fooLens = lensOf("foo", Foo::foo) { p, v -> p.copy(foo = v) }
        val foobarLens = lensOf("foobar", Foo::foobar) { p, v -> p.copy(foobar = v) }
        val barLens = lensOf("bar", Foo::bar) { p, v -> p.copy(bar = v) }

        val validate: Validation<Foo, Unit, Message> = validation { inspector ->
            add(Message(inspector.map(fooLens).path, "foo ist falsch"))
            add(Message(inspector.map(foobarLens).path, "foobar ist falsch"))
            addAll(Bar.validate(inspector.map(barLens), Unit))
        }
    }
}

class MessageFilterTests {

    @Test
    fun testMessagesWithoutFilterExpressionOnlyMatchesExactlyFittingPathes() = runTest {
        val initial = Foo("", "", Bar("", ""))
        val store = storeOf(initial, validation = Foo.validate)
        store.update(initial.copy(foo = "a"))

        val id = Id.next()
        render {
            span(id = id) {
                store.map(Foo.barLens).messages<Message>()
                    ?.map { messages -> messages.joinToString { it.text } }
                    ?.renderText()
            }
        }

        delay(100.milliseconds)
        val span = document.getElementById(id) as HTMLSpanElement
        assertEquals("bar ist falsch", span.textContent)
    }

    @Test
    fun testMessagesOfSubTreeMatchesAllSubPathes() = runTest {
        val initial = Foo("", "", Bar("", ""))
        val store = storeOf(initial, validation = Foo.validate)
        store.update(initial.copy(foo = "a"))

        val id = Id.next()
        render {
            span(id = id) {
                store.map(Foo.barLens).messagesOfSubModel<Message>()?.map { it.size.toString() }?.renderText()
            }
        }

        delay(100.milliseconds)
        val span = document.getElementById(id) as HTMLSpanElement
        assertEquals("3", span.textContent)
    }

    @Test
    fun testMessagesRespectFilterExpression() = runTest {
        val initial = Foo("", "", Bar("", ""))
        val store = storeOf(initial, validation = Foo.validate)
        store.update(initial.copy(foo = "a"))

        val id = Id.next()
        render {
            span(id = id) {
                // 4
                store.map(Foo.barLens).messages<Message> { it.text.contains("foo") }
                    ?.map { it.size.toString() }
                    ?.renderText()
                // 0
                store.map(Foo.barLens).messages<Message> { it.text.contains("richtig") }
                    ?.map { it.size.toString() }
                    ?.renderText()
            }
        }

        delay(100.milliseconds)
        val span = document.getElementById(id) as HTMLSpanElement
        assertEquals("40", span.textContent)
    }

    @Test
    fun testOverlappingFieldnamesDoNotMatchEachOthersPathes() = runTest {
        val initial = Foo("", "", Bar("", ""))
        val store = storeOf(initial, validation = Foo.validate)
        store.update(initial.copy(foo = "a"))
        /*
        Validation should result in messages with these pathes:
        ```
        .foo
        .foobar
        .bar.foo
        .bar.foobar
        ```
        Messages of `foo` should not appear in mapped store of `foobar` -> so no overlapping!
        */
        val id = Id.next()

        render {
            span(id = id) {
                // 1
                store.map(Foo.fooLens).messagesOfSubModel<Message>()?.map { it.size.toString() }?.renderText()
                // 1
                store.map(Foo.foobarLens).messagesOfSubModel<Message>()?.map { it.size.toString() }?.renderText()
                // 2
                store.map(Foo.barLens).messagesOfSubModel<Message>()?.map { it.size.toString() }?.renderText()
                // 1
                store.map(Foo.fooLens).messagesOfSubModel<Message>()?.map { it.size.toString() }?.renderText()
                // 1
                store.map(Foo.fooLens).messagesOfSubModel<Message>()?.map { it.size.toString() }?.renderText()
            }
        }

        delay(100.milliseconds)
        val span = document.getElementById(id) as HTMLSpanElement
        assertEquals("11311", span.textContent)
    }
}
