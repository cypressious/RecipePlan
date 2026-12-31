package de.rakhman.cooking.states

import de.rakhman.cooking.Database
import de.rakhman.cooking.PlatformContext
import de.rakhman.cooking.database.DriverFactory
import de.rakhman.cooking.events.ErrorEvent
import de.rakhman.cooking.events.NotificationEvent
import de.rakhman.cooking.repositories.DatabaseRepository
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.collectEventsAsync
import io.sellmair.evas.flow
import io.sellmair.evas.value
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import java.util.*
import kotlin.time.Duration.Companion.seconds

const val SHEET_ID = "SHEET"

/** Runs [launchRecipesState] with a fake Sheets API. */
abstract class RecipesStateTestCase {
    protected val spreadsheet = FakeSpreadsheet(
        recipes = (1..5).map { listOf("Recipe $it", "", "", if (it == 1) "5" else "") },
        plan = "1,2,3",
        shop = "4,5",
    )
    protected val fakeSheets = FakeSheets(SHEET_ID to spreadsheet)
    protected val database = Database(DriverFactory().createDriver())
    protected val repository = DatabaseRepository(database)

    protected val notifications = Channel<NotificationEvent>(Channel.UNLIMITED)
    protected val errors = Channel<ErrorEvent>(Channel.UNLIMITED)

    protected fun test(spreadsheetId: String? = SHEET_ID, block: suspend CoroutineScope.() -> Unit) =
        runBlocking(Dispatchers.Default + Events() + States()) {
            Locale.setDefault(Locale.US)
            spreadsheetId?.let { database.settingsQueries.insert(it) }
            val app = launch {
                collectEventsAsync<NotificationEvent> { notifications.send(it) }
                collectEventsAsync<ErrorEvent> { errors.send(it) }
                launchRecipesState(database, CompletableDeferred(fakeSheets.services), PlatformContext)
            }
            try {
                withTimeout(20.seconds) {
                    if (spreadsheetId != null) RecipesState.flow().first { it is RecipesState.Success }
                    block()
                }
            } finally {
                app.cancelAndJoin()
            }
        }

    protected suspend fun success() = RecipesState.value() as RecipesState.Success
}
