package de.rakhman.cooking.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.rakhman.cooking.photos.RecipePhotos
import de.rakhman.cooking.states.RecipeDto

const val RECIPE_PHOTO_TEST_TAG = "recipe-photo"

/** Null, e.g. in tests, means that no photos are shown. */
val LocalRecipePhotos = staticCompositionLocalOf<RecipePhotos?> { null }

/** A small photo of [recipe], or an icon in the color of its first tag if there is none. */
@Composable
fun RecipeThumbnail(recipe: RecipeDto, modifier: Modifier = Modifier) {
    RecipePhoto(recipe, modifier.size(56.dp).clip(RoundedCornerShape(8.dp))) { photoModifier ->
        val colors = recipe.tags.firstOrNull()?.let { tagColors(it) } ?: TagColors(
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(photoModifier.background(colors.container), contentAlignment = Alignment.Center) {
            Icon(PlanIcon, contentDescription = null, tint = colors.content)
        }
    }
}

/** The photo of [recipe], cropped to the size set by [modifier], or [placeholder] if there is none. */
@Composable
fun RecipePhoto(
    recipe: RecipeDto,
    modifier: Modifier,
    placeholder: @Composable (Modifier) -> Unit = {},
) {
    val photos = LocalRecipePhotos.current
    val url = recipe.url?.ifBlank { null }
    if (photos == null || url == null) {
        placeholder(modifier)
        return
    }
    var photo by remember(photos, url) { mutableStateOf(photos.getFromMemory(url)) }
    // Reserves the space, so that nothing moves or flickers when scrolling.
    var isLoading by remember(photos, url) { mutableStateOf(photo == null && photos.isDownloaded(url)) }
    LaunchedEffect(photos, url) {
        if (photo == null) photo = photos.load(url)
        isLoading = false
    }

    val loadedPhoto = photo
    if (loadedPhoto != null) {
        Image(
            bitmap = loadedPhoto,
            // Decorative: the title is next to it.
            contentDescription = null,
            modifier = modifier.testTag(RECIPE_PHOTO_TEST_TAG),
            contentScale = ContentScale.Crop,
        )
    } else if (isLoading) {
        Box(modifier)
    } else {
        placeholder(modifier)
    }
}
