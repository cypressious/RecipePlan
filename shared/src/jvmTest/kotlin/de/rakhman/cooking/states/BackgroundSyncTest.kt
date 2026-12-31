package de.rakhman.cooking.states

import de.rakhman.cooking.Database
import de.rakhman.cooking.PlatformContext
import de.rakhman.cooking.database.DriverFactory
import de.rakhman.cooking.repositories.DatabaseRepository
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.*

class BackgroundSyncTest {
    private val fakeSheets = FakeSheets(SHEET_ID to FakeSpreadsheet(listOf(listOf("Soup"), listOf("Salad")), "2", "1"))
    private val database = Database(DriverFactory().createDriver())
    private val repository = DatabaseRepository(database)
    private val signInRequired = mutableListOf<Boolean>()

    private suspend fun sync(authorization: BackgroundAuthorization) = syncInBackground(
        database = database,
        platformContext = PlatformContext,
        authorize = { authorization },
        setSignInRequired = { signInRequired += it },
    )

    private fun authorized() = BackgroundAuthorization.Authorized(fakeSheets.services.sheets)

    @Test
    fun updatesTheDatabase() = runTest {
        repository.updateSpreadsheetId(SHEET_ID)
        sync(authorized())

        assertEquals(listOf("Soup", "Salad"), repository.getRecipes().map { it.title })
        assertEquals(listOf(2L) to listOf(1L), repository.getPlan() to repository.getShop())
        assertEquals(listOf(false), signInRequired)
    }

    @Test
    fun asksToSignInWithoutRetrying() = runTest {
        repository.updateSpreadsheetId(SHEET_ID)
        sync(authorized())
        sync(BackgroundAuthorization.ConsentRequired)

        assertEquals(listOf(false, true), signInRequired)
        assertEquals(listOf(2L), repository.getPlan())
    }

    @Test
    fun failsIfNotAuthorized() = runTest {
        repository.updateSpreadsheetId(SHEET_ID)
        assertFailsWith<IOException> { sync(BackgroundAuthorization.Failed) }
        assertEquals(emptyList(), signInRequired)
    }

    @Test
    fun failsAndKeepsTheOldDataIfTheSheetCantBeRead() = runTest {
        repository.updateSpreadsheetId(SHEET_ID)
        sync(authorized())
        fakeSheets.failReads = true

        assertFailsWith<IOException> { sync(authorized()) }
        assertEquals(listOf(2L), repository.getPlan())
    }

    @Test
    fun doesNothingWithoutASpreadsheet() = runTest {
        sync(BackgroundAuthorization.ConsentRequired)
        sync(BackgroundAuthorization.Failed)
        assertEquals(emptyList(), signInRequired)
    }
}
