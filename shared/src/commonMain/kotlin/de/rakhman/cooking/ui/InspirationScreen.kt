package de.rakhman.cooking.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import de.rakhman.cooking.events.AddToPlanEvent
import de.rakhman.cooking.events.AddToShopEvent
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import io.sellmair.evas.compose.EvasLaunching
import io.sellmair.evas.compose.composeValue
import io.sellmair.evas.emitAsync
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random
import recipeplan.shared.generated.resources.*

private const val INSPIRATION_COUNT = 3

/** Suggests random recipes that aren't on the plan or shopping list. Tests pass a seeded [random]. */
@Composable
fun InspirationScreen(modifier: Modifier, random: Random = Random) {
    val state = RecipesState.composeValue() as? Success ?: return
    // If not null, only recipes with this tag are suggested.
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }
    // Selecting another tag starts over with new suggestions.
    var windowed by remember(selectedTag) {
        val tag = selectedTag
        mutableStateOf(
            state.recipes
                .filter { it.id !in state.shop && it.id !in state.plan }
                .filter { tag == null || tag in it.tags }
                .shuffled(random)
                // Keeps the last, smaller chunk, so a tag with fewer recipes than INSPIRATION_COUNT still shows them.
                .chunked(INSPIRATION_COUNT)
        )
    }
    var checked by remember(selectedTag) { mutableStateOf(List(INSPIRATION_COUNT) { false }) }

    Column(modifier.fillMaxSize()) {
        if (state.allTags.isNotEmpty()) {
            TagSelector(
                tags = state.allTags,
                selectedTag = selectedTag,
                onSelect = { selectedTag = it },
            )
            // Separates the tags from the suggestions scrolling below them, like the search on the recipes screen.
            HorizontalDivider()
        }

        InspirationContent(
            windowed = windowed,
            checked = checked,
            onChecked = { index -> checked = checked.mapIndexed { i, it -> if (i == index) true else it } },
            onNext = {
                windowed = windowed.drop(1)
                checked = List(INSPIRATION_COUNT) { false }
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/** A single row of [tags] that scrolls horizontally. Tapping the selected tag deselects it. */
@Composable
private fun TagSelector(tags: Set<String>, selectedTag: String?, onSelect: (String?) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            // Each RecipeTag adds 4.dp at its top and end, so the tags are 8.dp from the top and bottom, and 12.dp
            // from the start and end.
            .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
    ) {
        for (tag in tags) {
            val selected = tag == selectedTag
            RecipeTag(tag, selected, clickable = true, onClick = { onSelect(if (selected) null else tag) })
        }
    }
}

@Composable
private fun InspirationContent(
    windowed: List<List<RecipeDto>>,
    checked: List<Boolean>,
    onChecked: (index: Int) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier,
) {
    Box(modifier.fillMaxWidth()) {
        if (windowed.isEmpty()) {
            Text(stringResource(Res.string.no_entries), Modifier.padding(12.dp))
        } else {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp).padding(bottom = 64.dp)) {
                windowed.first().forEachIndexed { index, recipe ->
                    InspirationCard(
                        recipe = recipe,
                        isChecked = checked[index],
                        onChecked = { onChecked(index) },
                    )
                }
            }

            ExtendedFloatingActionButton(
                onClick = onNext,
                icon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(Res.string.next)) },
                text = { Text(stringResource(Res.string.next)) },
                modifier = Modifier.align(BottomCenter).padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun InspirationCard(
    recipe: RecipeDto,
    isChecked: Boolean,
    onChecked: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        colors = CardDefaults.cardColors()
            .copy(if (isChecked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
    ) {
        RecipeItem(recipe, slotRight = {
            AnimatedVisibility(visible = isChecked) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(Res.string.added),
                    modifier = Modifier.padding(end = 12.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
        })

        HorizontalDivider()

        Row(modifier = Modifier.defaultMinSize()) {
            IconButton(EvasLaunching {
                AddToPlanEvent(recipe.id).emitAsync()
                onChecked()
            }, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = stringResource(Res.string.add_to_plan),
                )
            }

            IconButton(EvasLaunching {
                AddToShopEvent(recipe.id).emitAsync()
                onChecked()
            }, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.ShoppingCart,
                    contentDescription = stringResource(Res.string.add_to_shop),
                )
            }
        }
    }
}
