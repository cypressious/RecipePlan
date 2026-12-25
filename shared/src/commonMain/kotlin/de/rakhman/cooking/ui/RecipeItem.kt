package de.rakhman.cooking.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import de.rakhman.cooking.getContext
import de.rakhman.cooking.openUrl
import de.rakhman.cooking.siteName
import de.rakhman.cooking.states.RecipeDto
import org.jetbrains.compose.resources.pluralStringResource
import recipeplan.shared.generated.resources.*

@Composable
fun RecipeItem(
    recipe: RecipeDto,
    modifier: Modifier = Modifier,
    showPhoto: Boolean = true,
    slotLeft: (@Composable RowScope.() -> Unit)? = null,
    slotRight: (@Composable RowScope.() -> Unit)? = null,
) {
    val context = getContext()
    Row(
        modifier = modifier
            .clickable(onClick = { recipe.url?.let { openUrl(it, context) } }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        slotLeft?.invoke(this)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (slotLeft == null) 16.dp else 0.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
                .weight(1f)
        ) {
            Text(
                text = recipe.title,
                fontSize = 18.sp,
            )
            if (recipe.counter > 0 || !recipe.url.isNullOrBlank()) {
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min).padding(top = 2.dp)
                ) {
                    if (recipe.counter > 0) {
                        Text(
                            text = pluralStringResource(Res.plurals.cooked_times, recipe.counter.toInt(), recipe.counter),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    recipe.url?.ifBlank { null }?.let {
                        if (recipe.counter > 0) {
                            VerticalDivider(Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp, bottom = 2.dp))
                        }

                        Text(
                            text = siteName(it),
                            maxLines = 1,
                            fontSize = 14.sp,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }

            if (recipe.tags.isNotEmpty()) {
                FlowRow(modifier = Modifier.padding(bottom = 4.dp)) {
                    recipe.tags.forEach {
                        RecipeTag(it)
                    }
                }
            }
        }

        if (showPhoto) {
            // Not higher than the text of a recipe with a link, so that the row doesn't grow when the photo appears.
            RecipePhoto(recipe, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
        }

        slotRight?.invoke(this)
    }
}

@Composable
fun RecipeTag(tag: String) {
    val colors = tagColors(tag)
    Text(
        text = tag,
        fontSize = 14.sp,
        color = colors.content,
        modifier = Modifier
            .padding(top = 4.dp, end = 4.dp)
            .background(colors.container, RoundedCornerShape(8.dp))
            .padding(vertical = 2.dp, horizontal = 8.dp)
    )
}

/** A tag that can be selected. Unlike [RecipeTag], it takes up at least 48.dp in height, so that it's easy to tap. */
@Composable
fun SelectableRecipeTag(tag: String, selected: Boolean, onClick: () -> Unit) {
    val colors = tagColors(tag)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(tag) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            selectedContainerColor = colors.container,
            selectedLabelColor = colors.content,
        ),
    )
}
