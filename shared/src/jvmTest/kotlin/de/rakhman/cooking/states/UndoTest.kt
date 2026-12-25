package de.rakhman.cooking.states

import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.http.LowLevelHttpResponse
import com.google.api.client.json.Json
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpRequest
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.api.services.drive.Drive
import com.google.api.services.sheets.v4.Sheets
import com.google.gson.Gson
import com.google.gson.JsonParser
import de.rakhman.cooking.Database
import de.rakhman.cooking.PlatformContext
import de.rakhman.cooking.backend.GoogleServices
import de.rakhman.cooking.database.DriverFactory
import de.rakhman.cooking.events.*
import io.sellmair.evas.Event
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.collectEventsAsync
import io.sellmair.evas.emit
import io.sellmair.evas.flow
import io.sellmair.evas.value
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import java.net.URI
import java.util.*
import kotlin.test.*
import kotlin.time.Duration.Companion.seconds

/** Tests undoing changes of the plan and shopping list with a fake Sheets API. */
class UndoTest {
    /** The cells of the fake Sheet. */
    private var plan = listOf(1L, 2L, 3L)
    private var shop = listOf(4L, 5L)
    private val counters = Collections.synchronizedMap(mutableMapOf(1L to 5L))
    @Volatile
    private var failWrites = false

    private val notifications = Channel<NotificationEvent>(Channel.UNLIMITED)
    private val errors = Channel<ErrorEvent>(Channel.UNLIMITED)

    private fun values(vararg rows: List<String>) = Gson().toJson(mapOf("values" to rows.toList()))

    private fun respond(method: String, path: String, body: String): Pair<Int, String> = synchronized(this) {
        val range = path.substringAfter("/values", "").removePrefix("/")
        when {
            method == "GET" && range == "Rezepte" ->
                200 to values(*(1L..5L).map { listOf("Recipe $it", "", "", "${counters[it] ?: 0}") }.toTypedArray())

            method == "GET" && range == "Plan!A1:A2" ->
                // The Sheets API leaves out empty cells.
                200 to values(*listOf(plan, shop).map { ids -> listOf(ids.joinToString(",")).filter { it.isNotEmpty() } }.toTypedArray())
            method == "GET" && range.startsWith("Rezepte!D") ->
                200 to values(listOf("${counters[range.removePrefix("Rezepte!D").toLong()] ?: 0}"))

            method == "POST" && failWrites -> 400 to """{"error":{"code":400,"message":"Failed"}}"""
            method == "POST" -> {
                for (data in JsonParser.parseString(body).asJsonObject["data"].asJsonArray.map { it.asJsonObject }) {
                    val cells = data["values"].asJsonArray.map { it.asJsonArray[0].asString }
                    val dataRange = data["range"].asString
                    if (dataRange == "Plan!A1:A2") {
                        val [newPlan, newShop] = cells.map { cell -> cell.split(",").filter { it.isNotEmpty() }.map { it.toLong() } }
                        plan = newPlan
                        shop = newShop
                    } else {
                        counters[dataRange.removePrefix("Rezepte!D").toLong()] = cells.single().toLong()
                    }
                }
                200 to "{}"
            }

            else -> fail("Unexpected request $method $path")
        }
    }

    private val transport = object : MockHttpTransport() {
        override fun buildRequest(method: String, url: String): LowLevelHttpRequest =
            object : MockLowLevelHttpRequest(url) {
                override fun execute(): LowLevelHttpResponse {
                    val [status, json] = respond(method, URI(url).path, contentAsString)
                    return MockLowLevelHttpResponse().setStatusCode(status).setContentType(Json.MEDIA_TYPE).setContent(json)
                }
            }
    }

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking(Dispatchers.Default + Events() + States()) {
        Locale.setDefault(Locale.US)
        val json = GsonFactory.getDefaultInstance()
        val services = GoogleServices(
            sheets = Sheets.Builder(transport, json, null).setApplicationName("test").build(),
            drive = Drive.Builder(transport, json, null).setApplicationName("test").build(),
        )
        val database = Database(DriverFactory().createDriver())
        database.settingsQueries.insert("SHEET")
        val app = launch {
            collectEventsAsync<NotificationEvent> { notifications.send(it) }
            collectEventsAsync<ErrorEvent> { errors.send(it) }
            launchRecipesState(database, CompletableDeferred(services), PlatformContext)
        }
        try {
            withTimeout(20.seconds) {
                RecipesState.flow().first { it is RecipesState.Success }
                block()
            }
        } finally {
            app.cancelAndJoin()
        }
    }

    private suspend fun change(event: Event): NotificationEvent {
        event.emit()
        return notifications.receive()
    }

    private fun assertLists(plan: List<Long>, shop: List<Long>) {
        assertEquals(plan to shop, this.plan to this.shop)
    }

    @Test
    fun undoesCooking() = test {
        val notification = change(RemoveFromPlanEvent(2, cooked = true))
        assertEquals("\"Recipe 2\" marked as cooked.", notification.message)
        assertLists(plan = listOf(1, 3), shop = listOf(4, 5))
        assertEquals(1, counters[2])

        assertNotNull(notification.undoEvent).emit()
        assertLists(plan = listOf(1, 2, 3), shop = listOf(4, 5))
        assertEquals(0, counters[2])
    }

    @Test
    fun undoesRemoving() = test {
        val removedFromPlan = change(RemoveFromPlanEvent(1, cooked = false))
        assertEquals("\"Recipe 1\" removed from plan.", removedFromPlan.message)
        val removedFromShop = change(RemoveFromShopEvent(5))
        assertLists(plan = listOf(2, 3), shop = listOf(4))

        assertNotNull(removedFromPlan.undoEvent).emit()
        assertNotNull(removedFromShop.undoEvent).emit()
        assertLists(plan = listOf(1, 2, 3), shop = listOf(4, 5))
        assertEquals(5, counters[1])
    }

    @Test
    fun undoesMovingToThePlan() = test {
        val notification = change(AddToPlanEvent(4))
        assertLists(plan = listOf(1, 2, 3, 4), shop = listOf(5))

        assertNotNull(notification.undoEvent).emit()
        assertLists(plan = listOf(1, 2, 3), shop = listOf(4, 5))
    }

    @Test
    fun undoesTransferringAllToThePlan() = test {
        shop = listOf(3, 4, 5)
        val notification = change(TransferAllToPlanEvent)
        assertLists(plan = listOf(1, 2, 3, 4, 5), shop = emptyList())

        assertNotNull(notification.undoEvent).emit()
        assertLists(plan = listOf(1, 2, 3), shop = listOf(3, 4, 5))
    }

    @Test
    fun undoKeepsLaterChangesByOthers() = test {
        val notification = change(TransferAllToPlanEvent)
        // Somebody else removes 1 from the plan and adds 2 to the shopping list.
        plan = listOf(2, 3, 4, 5)
        shop = listOf(2)

        assertNotNull(notification.undoEvent).emit()
        assertLists(plan = listOf(2, 3), shop = listOf(4, 5, 2))
    }

    @Test
    fun hasNothingToUndoIfNothingChanged() = test {
        assertNull(change(AddToPlanEvent(1)).undoEvent)
    }

    @Test
    fun keepsChangesMadeAtTheSameTime() = test {
        coroutineScope {
            launch { RemoveFromPlanEvent(1, cooked = true).emit() }
            launch { RemoveFromShopEvent(4).emit() }
            launch { AddToShopEvent(2).emit() }
        }
        assertLists(plan = listOf(2, 3), shop = listOf(5, 2))
        assertEquals(6, counters[1])
    }

    @Test
    fun showsNoMessageIfSavingFails() = test {
        failWrites = true
        RemoveFromPlanEvent(1, cooked = true).emit()
        errors.receive()
        assertTrue(notifications.tryReceive().isFailure)
        assertEquals(listOf(1L, 2L, 3L), (RecipesState.value() as RecipesState.Success).plan)
    }
}
