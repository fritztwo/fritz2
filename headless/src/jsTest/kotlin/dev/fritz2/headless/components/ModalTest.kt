package dev.fritz2.headless.components

import dev.fritz2.core.Id
import dev.fritz2.core.render
import dev.fritz2.core.storeOf
import dev.fritz2.headless.foundation.portalRoot
import dev.fritz2.headless.runTest
import kotlinx.browser.document
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ModalTest {

    @Test
    fun modalInRenderContextOpensItsPanel() = runTest {
        val panelId = "modal-panel-${Id.next()}"
        val opened = storeOf(false)
        render {
            portalRoot()
            modal {
                openState(opened)
                modalPanel(id = panelId) { button { +"Close" } }
            }
        }
        delay(100)

        opened.update(true)
        delay(100)

        assertNotNull(document.getElementById(panelId))
    }

    @Test
    fun modalWithCancelledJobDoesNotOpen() = runTest {
        val panelId = "modal-panel-${Id.next()}"
        val opened = storeOf(false)
        val modalJob = Job()
        render { portalRoot() }
        modal(modalJob) {
            openState(opened)
            modalPanel(id = panelId) { button { +"Close" } }
        }
        delay(100)

        modalJob.cancel()
        opened.update(true)
        delay(100)

        assertNull(document.getElementById(panelId))
    }

    @Test
    fun modalEndsWithReRenderingOfItsContext() = runTest {
        val panelId = "modal-panel-${Id.next()}"
        val opened = storeOf(false)
        val withModal = storeOf(true)
        render {
            portalRoot()
            withModal.data.render { show ->
                if (show) modal {
                    openState(opened)
                    modalPanel(id = panelId) { button { +"Close" } }
                }
            }
        }
        delay(100)

        withModal.update(false)
        delay(100)
        opened.update(true)
        delay(100)

        assertNull(document.getElementById(panelId))
    }
}
