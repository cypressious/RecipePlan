package de.rakhman.cooking.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import de.rakhman.cooking.photos.RecipePhotos
import de.rakhman.cooking.states.RecipeDto

const val RECIPE_PHOTO_TEST_TAG = "recipe-photo"

/** Null, e.g. in tests, means that no photos are shown. */
val LocalRecipePhotos = staticCompositionLocalOf<RecipePhotos?> { null }

/** The photo of [recipe], cropped to the size set by [modifier]. Takes up no space if there is none. */
@Composable
fun RecipePhoto(recipe: RecipeDto, modifier: Modifier) {
    val photos = LocalRecipePhotos.current ?: return
    val url = recipe.url?.ifBlank { null } ?: return
    var photo by remember(photos, url) { mutableStateOf(photos.getFromMemory(url)) }
    // Reserves the space, so that the text doesn't move when scrolling.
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
    }
}
