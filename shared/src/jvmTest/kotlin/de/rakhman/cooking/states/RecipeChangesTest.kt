package de.rakhman.cooking.states

import de.rakhman.cooking.events.AddEvent
import de.rakhman.cooking.events.DeleteEvent
import de.rakhman.cooking.events.UpdateEvent
import de.rakhman.cooking.navigation.Tab
import io.sellmair.evas.emit
import kotlin.test.*

/** Tests what adding, editing and deleting recipes writes to the Sheet. */
class RecipeChangesTest : RecipesStateTestCase() {
    private val rowsBefore = (1L..5L).associateWith { spreadsheet.recipe(it).toList() }

    private fun assertOtherRowsAreUnchanged(vararg changedIds: Long) {
        for ([id, row] in rowsBefore - changedIds.toSet()) assertEquals(row, spreadsheet.recipe(id))
    }

    @Test
    fun addsARecipeInANewRow() = test {
        AddEvent("Soup", "https://example.com/soup", setOf("Quick", "Vegan"), Tab.Recipes).emit()

        assertEquals(listOf("Soup", "https://example.com/soup", "", "", "Quick;Vegan"), spreadsheet.recipe(6))
        assertOtherRowsAreUnchanged()
        assertEquals(listOf(1L, 2L, 3L) to listOf(4L, 5L), spreadsheet.plan to spreadsheet.shop)

        val added = RecipeDto.create(6, "Soup", "https://example.com/soup", 0, setOf("Quick", "Vegan"))
        assertEquals(added, success().byId[6])
        assertEquals(added, repository.getRecipes().last())
        assertNull(success().byId[ID_TEMPORARY])
    }

    @Test
    fun addsARecipeToThePlan() = test {
        AddEvent("Soup", null, emptySet(), Tab.Plan).emit()
        assertEquals(listOf(1L, 2L, 3L, 6L) to listOf(4L, 5L), spreadsheet.plan to spreadsheet.shop)
        assertEquals(listOf(1L, 2L, 3L, 6L), success().plan)
    }

    @Test
    fun addsARecipeToTheShoppingList() = test {
        AddEvent("Soup", null, emptySet(), Tab.Shop).emit()
        assertEquals(listOf(1L, 2L, 3L) to listOf(4L, 5L, 6L), spreadsheet.plan to spreadsheet.shop)
        assertEquals(listOf(4L, 5L, 6L), success().shop)
    }

    @Test
    fun doesNotReuseTheRowOfADeletedRecipe() = test {
        DeleteEvent(5).emit()
        AddEvent("Soup", null, emptySet(), Tab.Recipes).emit()

        assertEquals("Recipe 5", spreadsheet.recipe(5)[0])
        assertEquals("Soup", spreadsheet.recipe(6)[0])
        assertEquals(listOf(1L, 2L, 3L, 4L, 6L), success().recipes.map { it.id })
    }

    @Test
    fun addsBelowRecipesAddedByOthers() = test {
        spreadsheet.write("Rezepte!A6", listOf(listOf("Added by somebody else")))
        AddEvent("Soup", null, emptySet(), Tab.Recipes).emit()

        assertEquals("Added by somebody else", spreadsheet.recipe(6)[0])
        assertEquals("Soup", spreadsheet.recipe(7)[0])
    }

    @Test
    fun updatesOnlyTheRowOfTheRecipe() = test {
        UpdateEvent(1, "Soup", "https://example.com/soup", setOf("Quick")).emit()

        // The counter is kept.
        assertEquals(listOf("Soup", "https://example.com/soup", "", "5", "Quick"), spreadsheet.recipe(1))
        assertOtherRowsAreUnchanged(1)
        assertEquals(RecipeDto.create(1, "Soup", "https://example.com/soup", 5, setOf("Quick")), success().byId[1])
    }

    @Test
    fun updatingCanRemoveTheUrlAndTags() = test {
        UpdateEvent(1, "Soup", "https://example.com/soup", setOf("Quick")).emit()
        UpdateEvent(1, "Soup", "", emptySet()).emit()

        assertEquals(listOf("Soup", "", "", "5", ""), spreadsheet.recipe(1))
        assertEquals(RecipeDto.create(1, "Soup", null, 5, emptySet()), success().byId[1])
    }

    @Test
    fun deletingOnlyMarksTheRow() = test {
        DeleteEvent(2).emit()

        assertEquals(listOf("Recipe 2", "", "deleted", ""), spreadsheet.recipe(2))
        assertOtherRowsAreUnchanged(2)
        assertEquals(listOf(1L, 3L, 4L, 5L), success().recipes.map { it.id })
        assertEquals(listOf(1L, 3L, 4L, 5L), repository.getRecipes().map { it.id })
    }

    @Test
    fun showsTheOldRecipesIfSavingFails() = test {
        val before = success()
        fakeSheets.failWrites = true

        AddEvent("Soup", null, emptySet(), Tab.Plan).emit()
        assertEquals(before, success())
        UpdateEvent(1, "Soup", null, emptySet()).emit()
        assertEquals(before, success())
        DeleteEvent(1).emit()
        assertEquals(before, success())

        repeat(3) { errors.receive() }
        assertOtherRowsAreUnchanged()
    }
}
