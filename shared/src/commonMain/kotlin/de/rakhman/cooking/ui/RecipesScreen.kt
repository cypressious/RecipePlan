@file:OptIn(ExperimentalMaterial3Api::class)

package de.rakhman.cooking.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.material3.SwipeToDismissBoxValue.Settled
import androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import de.rakhman.cooking.events.AddToPlanEvent
import de.rakhman.cooking.events.AddToShopEvent
import de.rakhman.cooking.events.ChangeScreenEvent
import de.rakhman.cooking.events.NotificationEvent
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import de.rakhman.cooking.navigation.Tab
import io.sellmair.evas.compose.composeValue
import io.sellmair.evas.compose.rememberEvasCoroutineScope
import io.sellmair.evas.emitAsync
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import recipeplan.shared.generated.resources.*

@Composable
fun RecipesScreen(modifier: Modifier) {
    val recipeState = RecipesState.composeValue()
    Column(modifier = modifier) {
        when (recipeState) {
            is Success -> {
                Recipes(recipeState)
            }

            Loading -> {
                ReloadableBox(modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(Modifier.align(Center))
                }
            }
        }
    }
}

enum class SortOrder(
    val comparator: Comparator<RecipeDto>
) {
    Name(compareBy { it.title.lowercase() }),
    Counter(compareByDescending<RecipeDto> { it.counter }.thenBy { it.title.lowercase() }),
}

private val tagsSaver = Saver<Set<String>, ArrayList<String>>(
    save = { ArrayList(it) },
    restore = { it.toSet() },
)

@Composable
private fun Recipes(state: RecipesState.Success) {
    val recipes = state.recipes
    // Saveable, so that they survive navigating to another screen and back.
    var filter by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(SortOrder.Name) }
    var tagsToShow by rememberSaveable(stateSaver = tagsSaver) { mutableStateOf(emptySet()) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp, 12.dp, 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val focusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current
        OutlinedTextField(
            modifier = Modifier.weight(1f).padding(end = 12.dp, bottom = 8.dp).focusRequester(focusRequester),
            value = filter,
            onValueChange = { filter = it },
            label = { Text(stringResource(Res.string.search)) },
            trailingIcon = {
                if (filter.isNotEmpty()) {
                    IconButton(
                        modifier = Modifier.padding(4.dp, 0.dp),
                        onClick = { filter = "" },
                    ) {
                        Icon(
                            Icons.Default.Clear,
                            contentDescription = stringResource(Res.string.clear_search),
                        )
                    }
                }
            },
            textStyle = LocalTextStyle.current.copy(fontSize = 18.sp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
        )

        CollectEvents<ChangeScreenEvent> { event ->
            if (event.tab == Tab.Recipes) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }

        IconButton(onClick = {
            sort = SortOrder.entries[(sort.ordinal + 1) % SortOrder.entries.size]
        }) {
            Icon(
                imageVector = vectorResource(Res.drawable.bootstrap_sort_down),
                contentDescription = stringResource(Res.string.sort),
                modifier = Modifier.size(24.dp)
            )
        }

        var showTagsFilter by remember { mutableStateOf(false) }

        IconButton(onClick = {
            showTagsFilter = true
        }) {
            Icon(
                imageVector = vectorResource(if (tagsToShow.isNotEmpty()) Res.drawable.tags_fill else Res.drawable.tags),
                contentDescription = stringResource(Res.string.filter_by_tags),
                modifier = Modifier.size(24.dp)
            )
        }

        if (showTagsFilter) {
            ModalBottomSheet(onDismissRequest = { showTagsFilter = false}) {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (tag in state.allTags) {
                        val shown = tag in tagsToShow
                        SelectableRecipeTag(
                            tag = tag,
                            selected = shown,
                            onClick = {
                                if (shown) tagsToShow -= tag else tagsToShow += tag
                            }
                        )
                    }
                }
            }
        }
    }

    HorizontalDivider()

    if (recipes.isEmpty()) {
        ReloadableBox(modifier = Modifier.fillMaxSize()) {
            Text(stringResource(Res.string.no_entries), fontSize = 20.sp, modifier = Modifier.align(Center))
        }
        return
    }

    val filteredList = remember(recipes, tagsToShow, filter, sort) {
        recipes
            .filter { tagsToShow.isEmpty() || it.tags.any { tag -> tag in tagsToShow } }
            .let { list ->
                if (filter.isEmpty()) {
                    list.sortedWith(sort.comparator)
                } else {
                    list
                        .filter { it.matchesFilter(filter.trim()) }
                        .sortedWith(compareByDescending<RecipeDto> {
                            it.title.startsWith(filter.trim(), ignoreCase = true)
                        }.thenByDescending {
                            it.title.contains(filter.trim(), ignoreCase = true)
                        })
                }
            }
    }

    val listState = rememberLazyListState()
    // Scroll to the top when the filter or sort order changes, but not when coming back to this screen.
    var scrolledToTopFor by rememberSaveable { mutableStateOf(filter + sort.name) }
    LaunchedEffect(filter, sort) {
        val key = filter + sort.name
        if (key != scrolledToTopFor) {
            scrolledToTopFor = key
            listState.scrollToItem(0)
        }
    }

    ReloadableBox(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = 70.dp),
        ) {
            items(
                count = filteredList.size,
                key = { i -> filteredList[i].id },
                itemContent = { i ->
                    val recipe = filteredList[i]

                    SwipeableRecipeItem(recipe)

                    if (i != filteredList.lastIndex) HorizontalDivider(modifier = Modifier.animateItem())
                },
            )
        }
    }
}

@Composable
private fun LazyItemScope.SwipeableRecipeItem(recipe: RecipeDto) {
    val dismissState = rememberSwipeToDismissBoxState(positionalThreshold = { totalDistance -> totalDistance * 0.4f })
    val scope = rememberEvasCoroutineScope()

    ListItemSwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            // Not composed for every item while scrolling.
            if (dismissState.dismissDirection == Settled) return@ListItemSwipeToDismissBox
            Icon(
                imageVector = if (dismissState.dismissDirection == StartToEnd) PlanIcon else Icons.Filled.ShoppingCart,
                contentDescription = if (dismissState.dismissDirection == StartToEnd) {
                    stringResource(Res.string.add_to_plan)
                } else {
                    stringResource(Res.string.add_to_shop)
                },
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary)
                    .wrapContentSize(if (dismissState.dismissDirection == StartToEnd) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 24.dp),
            )
        },
        onDismiss = {
            scope.launch {
                if (dismissState.dismissDirection == StartToEnd) {
                    AddToPlanEvent(recipe.id).emitAsync()
                    NotificationEvent(getString(Res.string.recipe_added_to_plan, recipe.title)).emitAsync()
                } else {
                    AddToShopEvent(recipe.id).emitAsync()
                    NotificationEvent(getString(Res.string.recipe_added_to_shop, recipe.title)).emitAsync()
                }
                dismissState.reset()
            }
        }
    ) {
        RecipeItem(
            recipe = recipe,
            modifier = Modifier.animateItem().background(MaterialTheme.colorScheme.background),
            slotRight = { RecipeDropdown(recipe, Tab.Recipes) }
        )
    }
}

/**
 * A [SwipeToDismissBox] for items of a vertically scrolling list.
 *
 * Compose decides between swiping and scrolling after the first few dp of movement. A drag that starts out flat and
 * then turns steep would swipe the item. Here the swipe needs [SWIPE_SLOP_FACTOR] times the normal touch slop
 * horizontally, while the list still starts scrolling after the normal touch slop vertically. So only a clearly
 * horizontal drag swipes the item.
 */
@Composable
internal fun ListItemSwipeToDismissBox(
    state: SwipeToDismissBoxState,
    backgroundContent: @Composable RowScope.() -> Unit,
    onDismiss: (SwipeToDismissBoxValue) -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val viewConfiguration = LocalViewConfiguration.current
    val swipeViewConfiguration = remember(viewConfiguration) {
        object : ViewConfiguration by viewConfiguration {
            override val touchSlop: Float = viewConfiguration.touchSlop * SWIPE_SLOP_FACTOR
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides swipeViewConfiguration) {
        SwipeToDismissBox(state = state, backgroundContent = backgroundContent, onDismiss = onDismiss) {
            // Clicks and other gestures inside the item keep the normal touch slop.
            CompositionLocalProvider(LocalViewConfiguration provides viewConfiguration) {
                content()
            }
        }
    }
}

private const val SWIPE_SLOP_FACTOR = 3f

private fun RecipeDto.matchesFilter(filter: String): Boolean =
    title.contains(filter, ignoreCase = true) ||
            url?.contains(filter, ignoreCase = true) == true

