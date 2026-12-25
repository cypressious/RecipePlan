package de.rakhman.cooking.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import de.rakhman.cooking.events.NotificationEvent
import de.rakhman.cooking.events.UndoPlanChangeEvent
import de.rakhman.cooking.states.PlanAndShop
import de.rakhman.cooking.states.PlanChange
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import io.sellmair.evas.emitAsync
import kotlinx.coroutines.runBlocking
import java.util.*
import kotlin.test.Test
import kotlin.test.assertEquals

class UndoSnackbarTest {
    private fun undo(id: Long) =
        UndoPlanChangeEvent(PlanChange(PlanAndShop(listOf(id), emptyList()), PlanAndShop(emptyList(), emptyList()), null))

    @Test
    fun undoBelongsToTheLatestMessage() = runComposeUiTest {
        Locale.setDefault(Locale.US)
        val events = Events()
        val undone = mutableListOf<UndoPlanChangeEvent>()
        setContent {
            installEvas(events, States()) {
                CollectEvents<UndoPlanChangeEvent> { undone += it }
                App()
            }
        }
        val first = undo(1)
        val second = undo(2)
        for ([message, undo] in listOf("First" to first, "Second" to second)) {
            runBlocking(events) { NotificationEvent(message, undo).emitAsync() }
            waitForIdle()
        }

        onNodeWithText("First").assertDoesNotExist()
        onNodeWithText("Second").assertIsDisplayed()
        onNodeWithText("Undo").performClick()
        waitForIdle()

        assertEquals(listOf(second), undone)
        onNodeWithText("Second").assertDoesNotExist()
    }

    @Test
    fun messageWithoutUndoHasNoButton() = runComposeUiTest {
        Locale.setDefault(Locale.US)
        val events = Events()
        setContent { installEvas(events, States()) { App() } }
        runBlocking(events) { NotificationEvent("Saved").emitAsync() }
        onNodeWithText("Saved").assertIsDisplayed()
        onNodeWithText("Undo").assertDoesNotExist()
    }
}
