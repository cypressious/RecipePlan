package de.rakhman.cooking.repositories

import de.rakhman.cooking.states.FakeSheets
import de.rakhman.cooking.states.FakeSpreadsheet
import de.rakhman.cooking.states.PlanAndShop
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.SHEET_ID
import kotlin.test.*

class SheetsRepositoryTest {
    private fun repository(spreadsheet: FakeSpreadsheet) =
        SheetsRepository(FakeSheets(SHEET_ID to spreadsheet).services.sheets, SHEET_ID)

    private fun recipes(vararg rows: List<String>) = repository(FakeSpreadsheet(rows.toList())).getRecipes()
    private fun planAndShop(plan: String, shop: String) =
        repository(FakeSpreadsheet(plan = plan, shop = shop)).getPlanAndShop()

    @Test
    fun readsAllColumns() {
        assertEquals(
            listOf(RecipeDto.create(1, "Soup", "https://example.com", 3, setOf("Quick", "Low carb"))),
            recipes(listOf(" Soup ", "https://example.com", "", "3", "Quick; Low carb;;")),
        )
    }

    @Test
    fun readsRowsWithMissingCells() {
        assertEquals(listOf(RecipeDto.create(1, "Soup", null, 0, emptySet())), recipes(listOf("Soup")))
    }

    @Test
    fun idIsTheRowNumberEvenAfterDeletedAndEmptyRows() {
        val recipes = recipes(listOf("Deleted", "", "deleted"), emptyList(), listOf("Soup"))
        assertEquals(listOf(3L to "Soup"), recipes.map { it.id to it.title })
    }

    @Test
    fun ignoresACounterThatIsNotANumber() {
        assertEquals(0, recipes(listOf("Soup", "", "", "often")).single().counter)
    }

    @Test
    fun readsAnEmptySpreadsheet() {
        val repository = repository(FakeSpreadsheet())
        assertEquals(emptyList(), repository.getRecipes())
        assertEquals(PlanAndShop(emptyList(), emptyList()), repository.getPlanAndShop())
        assertEquals(1, repository.getNewId())
    }

    @Test
    fun readsPlanAndShop() {
        assertEquals(PlanAndShop(listOf(1, 2), listOf(3)), planAndShop("1,2", "3"))
        assertEquals(PlanAndShop(emptyList(), listOf(3)), planAndShop("", "3"))
    }

    @Test
    fun readsPlanAndShopEditedByHand() {
        assertEquals(PlanAndShop(listOf(1, 2), listOf(3, 4)), planAndShop("1, 2", " 3,,4, "))
        assertEquals(PlanAndShop(listOf(1), emptyList()), planAndShop("1,soup", " "))
    }

    @Test
    fun counterDoesNotBecomeNegative() {
        val spreadsheet = FakeSpreadsheet(listOf(listOf("Soup")))
        repository(spreadsheet).updatePlanAndShop(PlanAndShop(listOf(1), emptyList()), CounterChange(1, -1))
        assertEquals(0, spreadsheet.counter(1))
        assertEquals("0", spreadsheet.recipe(1)[3])
    }
}
