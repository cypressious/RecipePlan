package de.rakhman.cooking.states

import de.rakhman.cooking.events.*
import io.sellmair.evas.Event
import io.sellmair.evas.emit
import kotlinx.coroutines.*
import kotlin.test.*

class UndoTest : RecipesStateTestCase() {
    private suspend fun change(event: Event): NotificationEvent {
        event.emit()
        return notifications.receive()
    }

    private fun assertLists(plan: List<Long>, shop: List<Long>) {
        assertEquals(plan to shop, spreadsheet.plan to spreadsheet.shop)
    }

    @Test
    fun undoesCooking() = test {
        val notification = change(RemoveFromPlanEvent(2, cooked = true))
        assertEquals("\"Recipe 2\" marked as cooked.", notification.message)
        assertLists(plan = listOf(1, 3), shop = listOf(4, 5))
        assertEquals(1, spreadsheet.counter(2))

        assertNotNull(notification.undoEvent).emit()
        assertLists(plan = listOf(1, 2, 3), shop = listOf(4, 5))
        assertEquals(0, spreadsheet.counter(2))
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
        assertEquals(5, spreadsheet.counter(1))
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
        spreadsheet.shop = listOf(3, 4, 5)
        val notification = change(TransferAllToPlanEvent)
        assertLists(plan = listOf(1, 2, 3, 4, 5), shop = emptyList())

        assertNotNull(notification.undoEvent).emit()
        assertLists(plan = listOf(1, 2, 3), shop = listOf(3, 4, 5))
    }

    @Test
    fun undoKeepsLaterChangesByOthers() = test {
        val notification = change(TransferAllToPlanEvent)
        // Somebody else removes 1 from the plan and adds 2 to the shopping list.
        spreadsheet.plan = listOf(2, 3, 4, 5)
        spreadsheet.shop = listOf(2)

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
        assertEquals(6, spreadsheet.counter(1))
    }

    @Test
    fun showsNoMessageIfSavingFails() = test {
        fakeSheets.failWrites = true
        RemoveFromPlanEvent(1, cooked = true).emit()
        errors.receive()
        assertTrue(notifications.tryReceive().isFailure)
        assertEquals(listOf(1L, 2L, 3L), success().plan)
    }
}
