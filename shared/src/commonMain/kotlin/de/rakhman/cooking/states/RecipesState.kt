package de.rakhman.cooking.states

import com.google.api.services.sheets.v4.model.Sheet
import com.google.api.services.sheets.v4.model.SheetProperties
import com.google.api.services.sheets.v4.model.Spreadsheet
import com.google.api.services.sheets.v4.model.SpreadsheetProperties
import de.rakhman.cooking.Database
import de.rakhman.cooking.PlatformContext
import de.rakhman.cooking.backend.GoogleServices
import de.rakhman.cooking.backend.copyPermissions
import de.rakhman.cooking.backend.createGoogleDoc
import de.rakhman.cooking.backend.DocPhoto
import de.rakhman.cooking.backend.InstagramPost
import de.rakhman.cooking.backend.fetchInstagramCaption
import de.rakhman.cooking.photos.downloadImage
import de.rakhman.cooking.photos.scalePhoto
import org.jetbrains.compose.resources.decodeToImageBitmap
import java.io.IOException
import de.rakhman.cooking.events.*
import de.rakhman.cooking.navigation.NavigationRequest
import de.rakhman.cooking.navigation.Screen
import de.rakhman.cooking.navigation.Tab
import de.rakhman.cooking.repositories.CounterChange
import de.rakhman.cooking.repositories.DatabaseRepository
import de.rakhman.cooking.repositories.SHEET_NAME_PLAN
import de.rakhman.cooking.repositories.SHEET_NAME_RECIPES
import de.rakhman.cooking.repositories.SheetsRepository
import de.rakhman.cooking.updateWidget
import io.sellmair.evas.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import recipeplan.shared.generated.resources.*

sealed class RecipesState : State {
    data object Loading : RecipesState()
    data class Success(val recipes: List<RecipeDto>, val plan: List<Long>, val shop: List<Long>) : RecipesState() {
        val byId: Map<Long, RecipeDto> = recipes.associateBy { it.id }
        val allTags: Set<String> = recipes.flatMap { it.tags }.sorted().toSet()
    }

    companion object Key : State.Key<RecipesState> {
        override val default: RecipesState get() = Loading
    }
}

/** A data class, so that a sync without changes results in an equal [RecipesState] and doesn't recompose the lists. */
@ConsistentCopyVisibility
data class RecipeDto private constructor(
    val id: Long,
    val title: String,
    val url: String?,
    val counter: Long,
    val tags: Set<String>,
) {
    init {
        require(url == null || url.isNotEmpty()) { "URL must be null or non-empty" }
        require(tags.none { it.isBlank() }) { "Tags must not contain blank items" }
    }

    companion {
        const val SEPARATOR_TAGS = ";"

        fun create(
            id: Long,
            title: String,
            url: String?,
            counter: Long,
            tagsString: String?,
        ) = create(
            id = id,
            title = title,
            url = url,
            counter = counter,
            tagsSet = tagsString?.trim()?.split(SEPARATOR_TAGS)?.map { it.trim() }?.filter { it.isNotBlank() }?.toSet().orEmpty()
        )

        fun create(
            id: Long,
            title: String,
            url: String?,
            counter: Long,
            tagsSet: Set<String>,
        ) = RecipeDto(id, title, url?.ifBlank { null }, counter, tagsSet)
    }
}

const val ID_TEMPORARY = -1L

class RecipeContext(
    val database: DatabaseRepository,
    val sheets: SheetsRepository,
    val platformContext: PlatformContext
) {
    val planMutex = Mutex()
    val syncMutex = Mutex()
}

fun CoroutineScope.launchRecipesState(
    database: Database,
    services: Deferred<GoogleServices>,
    platformContext: PlatformContext
) {
    val databaseRepository = DatabaseRepository(database)
    launchState(SettingsState) {
        val spreadSheetsId = databaseRepository.getSpreadSheetIdOrNull()
        if (spreadSheetsId != null) {
            emit(SettingsState(spreadSheetsId))
        } else {
            NavigationRequest.set(NavigationRequest(Screen.Settings))
        }

        collectEventsAsync<SpreadsheetIdChangedEvent> {
            val id = it.id

            databaseRepository.updateSpreadsheetId(id)

            emit(id?.let(::SettingsState))
        }

        collectEventsAsync<CreateSpreadsheetEvent>(Dispatchers.IO) {
            try {
                SavingSettingsState.set(SavingSettingsState.Saving)
                val sheets = services.await().sheets
                val result = sheets.spreadsheets().create(Spreadsheet().apply {
                    properties = SpreadsheetProperties().apply { title = "Recipes" }
                    this.sheets = listOf(
                        Sheet().apply { properties = SheetProperties().apply { title = SHEET_NAME_RECIPES } },
                        Sheet().apply { properties = SheetProperties().apply { title = SHEET_NAME_PLAN } },
                    )
                }).execute()
                SpreadsheetIdChangedEvent(result.spreadsheetId).emit()
            } catch (e: Exception) {
                ErrorEvent(e).emit()
            } finally {
                SavingSettingsState.set(SavingSettingsState.NotSaving)
            }
        }
    }

    collectEventsAsync<ConvertInstagramToDocEvent>(Dispatchers.IO) {
        convertInstagramToDoc(it, services)
    }

    launch {
        SettingsState.flow().collectLatest {
            val spreadSheetsId = it?.spreadSheetsId
            if (!spreadSheetsId.isNullOrBlank()) {
                coroutineScope {
                    context(RecipeContext(
                        database = databaseRepository,
                        sheets = SheetsRepository(services.await().sheets, spreadSheetsId),
                        platformContext = platformContext
                    )) {
                        launchRecipesStateInternal()
                    }
                }
            }
        }
    }
}

/**
 * Creates a Google Doc from the description of an Instagram post and shares it like the spreadsheet.
 * Always answers with an [InstagramConvertedEvent].
 */
private suspend fun convertInstagramToDoc(event: ConvertInstagramToDocEvent, services: Deferred<GoogleServices>) {
    try {
        val post = fetchInstagramCaption(event.instagramUrl)
        val title = event.title.trim().ifBlank {
            post.caption.lineSequence().map { it.trim() }.first { it.isNotEmpty() }.take(100)
        }
        val drive = services.await().drive
        val doc = createGoogleDoc(drive, title, post.caption, post.canonicalUrl, downloadDocPhoto(post))

        val spreadSheetsId = SettingsState.value()?.spreadSheetsId
        val message = if (spreadSheetsId != null) {
            try {
                val result = copyPermissions(drive, spreadSheetsId, doc.id)
                result.listError?.printStackTrace()
                result.failures.forEach { it.printStackTrace() }
                when {
                    result.failures.isNotEmpty() -> Res.string.doc_sharing_failed
                    result.listError == null -> Res.string.converted_to_google_doc
                    result.copied > 0 -> Res.string.doc_shared_with_owner_only
                    else -> Res.string.doc_sharing_failed
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Res.string.doc_sharing_failed
            }
        } else {
            Res.string.converted_to_google_doc
        }

        NotificationEvent(getString(message)).emit()
        InstagramConvertedEvent(event.instagramUrl, doc.url, title).emit()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        ErrorEvent(e).emit()
        InstagramConvertedEvent(event.instagramUrl, null, null).emit()
    }
}

/** The photo of [post], or null if it can't be loaded, as the Doc is also useful without it. */
private fun downloadDocPhoto(post: InstagramPost): DocPhoto? {
    val jpeg = try {
        post.photoUrl?.let(::downloadImage)?.let(::scalePhoto) ?: return null
    } catch (e: IOException) {
        e.printStackTrace()
        return null
    }
    val bitmap = jpeg.decodeToImageBitmap()
    return DocPhoto(jpeg, bitmap.width, bitmap.height)
}

context(c: RecipeContext)
private fun CoroutineScope.launchRecipesStateInternal() = launch {
    setStateFromDatabase(c.database)
    collectEventsAsyncCatchingErrors<ReloadEvent> { syncWithSheets() }
    collectEventsAsyncCatchingErrors<DeleteEvent> { setDeleted(it.id) }
    collectEventsAsyncCatchingErrors<AddEvent> { addRecipe(it.title, it.url, it.target, it.tags) }
    collectEventsAsyncCatchingErrors<UpdateEvent> { updateRecipe(it.id, it.title, it.url, it.tags) }
    collectEventsAsyncCatchingErrors<AddToPlanEvent> { event ->
        changePlanAndShop(message = recipeMessage(Res.string.recipe_added_to_plan, event.id).takeIf { event.notify }) {
            PlanAndShop(plan = (it.plan + event.id).distinct(), shop = it.shop - event.id)
        }
    }
    collectEventsAsyncCatchingErrors<RemoveFromPlanEvent> { event ->
        val message = if (event.cooked) Res.string.recipe_cooked else Res.string.recipe_removed_from_plan
        changePlanAndShop(
            message = recipeMessage(message, event.id),
            cookedId = event.id.takeIf { event.cooked },
        ) {
            it.copy(plan = it.plan - event.id)
        }
    }
    collectEventsAsyncCatchingErrors<AddToShopEvent> { event ->
        changePlanAndShop(message = recipeMessage(Res.string.recipe_added_to_shop, event.id).takeIf { event.notify }) {
            it.copy(shop = (it.shop + event.id).distinct())
        }
    }
    collectEventsAsyncCatchingErrors<RemoveFromShopEvent> { event ->
        changePlanAndShop(message = recipeMessage(Res.string.recipe_removed_from_shop, event.id)) {
            it.copy(shop = it.shop - event.id)
        }
    }
    collectEventsAsyncCatchingErrors<TransferAllToPlanEvent> {
        changePlanAndShop(message = getString(Res.string.all_items_transferred_to_plan)) {
            PlanAndShop(plan = (it.plan + it.shop).distinct(), shop = emptyList())
        }
    }
    collectEventsAsyncCatchingErrors<UndoPlanChangeEvent> { undoPlanChange(it.change) }

    ReloadEvent.emit()
}

context(c: RecipeContext)
private inline fun <reified T : Event> CoroutineScope.collectEventsAsyncCatchingErrors(
    crossinline f: suspend (T) -> Unit
) {
    collectEventsAsync<T> { event ->
        try {
            SyncState.setSyncing()
            f(event)
        } catch (e: Exception) {
            ErrorEvent(e).emit()
            setStateFromDatabase(c.database)
        } finally {
            SyncState.setNotSyncing()
        }
    }
}

context(c: RecipeContext)
private suspend fun setDeleted(id: Long) {
    val state = RecipesState.value()
    if (state is Success) {
        RecipesState.set(RecipesState.Success(state.recipes.filter { it.id != id }, state.plan, state.shop))
    }
    withContext(Dispatchers.IO) {
        c.sheets.delete(id)
    }
    syncWithSheets()
}

private suspend fun recipeMessage(message: StringResource, recipeId: Long): String? =
    (RecipesState.value() as? Success)?.byId?.get(recipeId)?.let { getString(message, it.title) }

/**
 * Applies [change] to the plan and shopping list, and raises the counter of the recipe [cookedId]. Once that is saved,
 * shows [message] with an undo button.
 */
context(c: RecipeContext)
private suspend fun changePlanAndShop(
    message: String?,
    cookedId: Long? = null,
    change: (PlanAndShop) -> PlanAndShop,
) {
    changePlanAndShopOptimistically(change)
    val planChange = savePlanAndShop(change, cookedId?.let { CounterChange(it, 1) })
    if (message != null) {
        NotificationEvent(message, UndoPlanChangeEvent(planChange).takeUnless { planChange.isEmpty }).emitAsync()
    }
    syncWithSheets()
}

context(c: RecipeContext)
private suspend fun undoPlanChange(planChange: PlanChange) {
    changePlanAndShopOptimistically(planChange::undoIn)
    savePlanAndShop(planChange::undoIn, planChange.cookedId?.let { CounterChange(it, -1) })
    syncWithSheets()
}

private suspend fun changePlanAndShopOptimistically(change: (PlanAndShop) -> PlanAndShop) {
    val state = RecipesState.value() as? Success ?: return
    val changed = change(PlanAndShop(state.plan, state.shop))
    RecipesState.set(RecipesState.Success(state.recipes, changed.plan, changed.shop))
}

/** Applies [change] to the plan and shopping list in the Sheet, which may differ from those shown. */
context(c: RecipeContext)
private suspend fun savePlanAndShop(
    change: (PlanAndShop) -> PlanAndShop,
    counterChange: CounterChange? = null,
): PlanChange = withContext(Dispatchers.IO) {
    // Otherwise, a change made between reading and writing, e.g. by ticking two recipes quickly, would be lost.
    c.planMutex.withLock {
        val before = c.sheets.getPlanAndShop()
        val after = change(before)
        c.sheets.updatePlanAndShop(after, counterChange)
        PlanChange(before, after, cookedId = counterChange?.recipeId)
    }
}

context(c: RecipeContext)
private suspend fun updateRecipe(id: Long, title: String, url: String?, tags: Set<String>) {
    val state = RecipesState.value()

    if (state is Success) {
        RecipesState.set(
            RecipesState.Success(
                state.recipes.map { if (it.id == id) RecipeDto.create(id, title, url, it.counter, tags) else it },
                state.plan,
                state.shop,
            )
        )
    }

    withContext(Dispatchers.IO) {
        c.sheets.updateRecipe(id, title, url, tags)
    }

    syncWithSheets()
}

context(c: RecipeContext)
private suspend fun addRecipe(title: String, url: String?, target: Tab, tags: Set<String>) {
    val state = RecipesState.value()
    if (state is Success) {
        RecipesState.set(
            RecipesState.Success(
                state.recipes + RecipeDto.create(ID_TEMPORARY, title, url, 0, tags),
                state.plan.let { if (target == Plan) it + ID_TEMPORARY else it },
                state.shop.let { if (target == Shop) it + ID_TEMPORARY else it },
            )
        )
    }

    withContext(Dispatchers.IO) {
        val id = c.sheets.getNewId()
        c.sheets.updateRecipe(id, title, url, tags)

        when (target) {
            Shop -> savePlanAndShop({ it.copy(shop = it.shop + id) })
            Plan -> savePlanAndShop({ it.copy(plan = it.plan + id) })
            else -> Unit
        }
    }

    syncWithSheets()
}

context(c: RecipeContext)
suspend fun syncWithSheets() = withContext(Dispatchers.IO) {
    // Otherwise, a slow sync could overwrite the result of a later one.
    c.syncMutex.withLock {
        val recipesDeferred = async { c.sheets.getRecipes() }
        val planDeferred = async { c.sheets.getPlanAndShop() }

        val recipes = recipesDeferred.await()
        val planAndShop = planDeferred.await()
        val plan = planAndShop.plan
        val shop = planAndShop.shop

        c.database.updateWith(recipes, plan, shop)
        withContext(Dispatchers.Default) { updateWidget(c.platformContext) }

        coroutineContext.statesOrNull?.setState(RecipesState, RecipesState.Success(recipes, plan, shop))
    }
}

private suspend fun setStateFromDatabase(database: DatabaseRepository) {
    val recipes = database.getRecipes()
    RecipesState.set(
        if (recipes.isNotEmpty()) {
            RecipesState.Success(
                recipes = recipes,
                plan = database.getPlan(),
                shop = database.getShop(),
            )
        } else {
            RecipesState.Loading
        }
    )
}
