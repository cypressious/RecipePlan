package de.rakhman.cooking.states

import de.rakhman.cooking.events.ConvertInstagramToDocEvent
import de.rakhman.cooking.events.CreateSpreadsheetEvent
import de.rakhman.cooking.events.InstagramConvertedEvent
import de.rakhman.cooking.events.SpreadsheetIdChangedEvent
import de.rakhman.cooking.navigation.NavigationRequest
import de.rakhman.cooking.navigation.Screen
import io.sellmair.evas.collectEventsAsync
import io.sellmair.evas.emit
import io.sellmair.evas.flow
import io.sellmair.evas.value
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.test.*
import kotlin.time.Duration.Companion.milliseconds

class SettingsTest : RecipesStateTestCase() {
    /** Repeats the event until it was handled, as nothing tells when the app has started to listen to it. */
    private suspend fun createSpreadsheetUntil(isHandled: suspend () -> Boolean) {
        do {
            CreateSpreadsheetEvent.emit()
            delay(10.milliseconds)
        } while (!isHandled())
    }

    @Test
    fun asksForASpreadsheet() = test(spreadsheetId = null) {
        assertEquals(Screen.Settings, NavigationRequest.flow().first { it != null }?.screen)
    }

    @Test
    fun createsASpreadsheet() = test(spreadsheetId = null) {
        createSpreadsheetUntil { SettingsState.value() != null }

        assertEquals("CREATED", SettingsState.value()?.spreadSheetsId)
        assertEquals("CREATED", repository.getSpreadSheetIdOrNull())
        assertEquals(SavingSettingsState.NotSaving, SavingSettingsState.value())
        assertEquals(emptyList(), (RecipesState.flow().first { it is RecipesState.Success } as RecipesState.Success).recipes)
    }

    @Test
    fun reportsThatNoSpreadsheetCouldBeCreated() = test(spreadsheetId = null) {
        fakeSheets.failWrites = true
        createSpreadsheetUntil { errors.tryReceive().isSuccess }

        assertNull(SettingsState.value())
        assertNull(repository.getSpreadSheetIdOrNull())
        assertEquals(SavingSettingsState.NotSaving, SavingSettingsState.value())
    }

    @Test
    fun switchesToAnotherSpreadsheet() = test {
        fakeSheets.spreadsheets["OTHER"] = FakeSpreadsheet(recipes = listOf(listOf("Other recipe")), shop = "1")
        SpreadsheetIdChangedEvent("OTHER").emit()

        val state = RecipesState.flow().first { it is RecipesState.Success && it.recipes.size == 1 } as RecipesState.Success
        assertEquals(RecipesState.Success(listOf(RecipeDto.create(1, "Other recipe", null, 0, "")), emptyList(), listOf(1)), state)
        assertEquals("OTHER", repository.getSpreadSheetIdOrNull())
        assertEquals(5, spreadsheet.read("Rezepte").size)
    }

    @Test
    fun signingOutDeletesTheLocalData() = test {
        SpreadsheetIdChangedEvent(null).emit()

        assertNull(SettingsState.flow().first { it == null })
        assertNull(repository.getSpreadSheetIdOrNull())
        assertEquals(emptyList(), repository.getRecipes())
        assertEquals(emptyList(), repository.getPlan())
        assertEquals(emptyList(), repository.getShop())
    }

    @Test
    fun answersAFailedConversionToADoc() = test {
        val answer = CompletableDeferred<InstagramConvertedEvent>()
        val listener = collectEventsAsync<InstagramConvertedEvent>(start = CoroutineStart.UNDISPATCHED) { answer.complete(it) }
        ConvertInstagramToDocEvent("https://example.com", "Soup").emit()

        assertNull(answer.await().docUrl)
        errors.receive()
        listener.cancel()
    }
}
