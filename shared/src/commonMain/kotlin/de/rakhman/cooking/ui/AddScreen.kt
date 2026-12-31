package de.rakhman.cooking.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.network.parseGetRequest
import de.rakhman.cooking.backend.isInstagramUrl
import de.rakhman.cooking.getContext
import de.rakhman.cooking.openUrl
import de.rakhman.cooking.events.AddEvent
import de.rakhman.cooking.events.ConvertInstagramToDocEvent
import de.rakhman.cooking.events.InstagramConvertedEvent
import de.rakhman.cooking.events.NotificationEvent
import de.rakhman.cooking.events.UpdateEvent
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import de.rakhman.cooking.navigation.InterceptBack
import de.rakhman.cooking.navigation.LocalNavigator
import de.rakhman.cooking.navigation.Tab
import io.sellmair.evas.compose.EvasLaunching
import io.sellmair.evas.compose.composeValue
import io.sellmair.evas.emitAsync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import recipeplan.shared.generated.resources.*

private val urlRegex =
    Regex("""https?://(www\.)?[-a-zA-Z0-9@:%._+~#=]{1,256}\.[a-zA-Z0-9()]{1,6}\b([-a-zA-Z0-9()@:%_+.~#?&/=]*)""")

@Composable
fun AddScreen(modifier: Modifier, target: Tab, editingRecipeId: Long?, initialData: String?) {
    if (editingRecipeId == null) {
        AddForm(modifier, target, null, initialData)
        return
    }

    val recipesState = RecipesState.composeValue()
    val editingRecipe = (recipesState as? Success)?.byId?.get(editingRecipeId)
    when {
        editingRecipe != null -> AddForm(modifier, target, editingRecipe, initialData)
        // E.g. after the back stack was restored on app start.
        recipesState is Loading -> Box(modifier.fillMaxSize(), contentAlignment = Center) {
            CircularProgressIndicator()
        }
        // The recipe was deleted in the meantime.
        else -> {
            val navigator = LocalNavigator.current
            LaunchedEffect(Unit) { navigator.goBack() }
        }
    }
}

@Composable
private fun AddForm(modifier: Modifier, initialTarget: Tab, editingRecipe: RecipeDto?, initialData: String?) {
    val navigator = LocalNavigator.current
    var target by remember { mutableStateOf(initialTarget) }
    var tags by remember { mutableStateOf(editingRecipe?.tags ?: emptySet()) }
    val newTag = rememberTextFieldState()

    Column(modifier.fillMaxSize()) {
        // The values without the user's changes. Syncing can change editingRecipe in the meantime, so remember them.
        var initialTitle by remember { mutableStateOf(editingRecipe?.title ?: "") }
        val initialUrl = remember { editingRecipe?.url ?: initialData?.let { urlRegex.find(it) }?.value ?: "" }
        val initialTags = remember { tags }
        var title by remember { mutableStateOf(initialTitle) }
        var url by remember { mutableStateOf(initialUrl) }
        // The Instagram URL that is currently being converted to a Google Doc, if any.
        var convertingUrl by remember { mutableStateOf<String?>(null) }
        CollectEvents<InstagramConvertedEvent> { event ->
            if (event.instagramUrl != convertingUrl) return@CollectEvents
            convertingUrl = null
            // Only apply the result if the user didn't change the URL in the meantime.
            if (event.docUrl != null && event.instagramUrl == url) {
                url = event.docUrl
                if (title.isBlank()) title = event.docTitle.orEmpty()
            }
        }
        LaunchedEffect(url) {
            // The title of Instagram pages is just "Instagram", so don't use it.
            if (title.isNotEmpty() || url.isEmpty() || isInstagramUrl(url)) return@LaunchedEffect
            val pageTitle = withContext(Dispatchers.IO) {
                try {
                    Ksoup.parseGetRequest(url).title()
                } catch (e: Exception) {
                    if (e is CancellationException) {
                        ensureActive()
                    }
                    e.printStackTrace()
                    null
                }
            }
            // The user may have entered a title while the page was loading.
            if (pageTitle != null && title.isEmpty()) {
                title = pageTitle
                initialTitle = pageTitle
            }
        }
        ConfirmDiscardingChanges(
            hasChanges = title != initialTitle || url != initialUrl || tags != initialTags ||
                    newTag.toTagOrNull() != null || convertingUrl != null
        )

        val enabled = title.isNotBlank() && (url.isBlank() || url.matches(urlRegex)) && convertingUrl == null
        val submit = EvasLaunching {
            val tags = tags + listOfNotNull(newTag.toTagOrNull())
            if (editingRecipe != null) {
                NotificationEvent(getString(Res.string.recipe_saved, title.trim())).emitAsync()
                UpdateEvent(editingRecipe.id, title.trim(), url, tags).emitAsync()
                navigator.goBack()
            } else {
                NotificationEvent(getString(Res.string.recipe_added, title.trim())).emitAsync()
                AddEvent(title.trim(), url.ifBlank { null }, tags, target).emitAsync()
                navigator.goBack()
                // Show the list the recipe was added to.
                if (navigator.currentTab != target) navigator.selectTab(target)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            val focusManager = LocalFocusManager.current

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(Res.string.title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                keyboardOptions = KeyboardOptions(imeAction = Next),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.moveFocus(Next) }),
            )

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text(stringResource(Res.string.url)) },
                trailingIcon = if (url.matches(urlRegex)) {
                    {
                        val context = getContext()
                        IconButton(onClick = { openUrl(url, context) }) {
                            Icon(OpenInNewIcon, contentDescription = stringResource(Res.string.open_url))
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                keyboardOptions = KeyboardOptions(imeAction = Done),
                keyboardActions = KeyboardActions(
                    onDone = { if (enabled) submit() }),
            )

            if (isInstagramUrl(url)) {
                val converting = convertingUrl != null
                FilledTonalButton(
                    onClick = EvasLaunching {
                        convertingUrl = url
                        ConvertInstagramToDocEvent(url, title.trim()).emitAsync()
                    },
                    enabled = !converting,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                ) {
                    if (converting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.converting_to_google_doc))
                    } else {
                        Text(stringResource(Res.string.convert_to_google_doc))
                    }
                }
            }

            FlowRow(
                modifier = Modifier.padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val recipeState = RecipesState.composeValue()
                var allTags by remember { mutableStateOf((recipeState as? Success)?.allTags.orEmpty()) }
                // React to recipe state changes (e.g., when loading finishes), and keep any user-added tags
                LaunchedEffect(recipeState) {
                    val newTags = (recipeState as? Success)?.allTags.orEmpty()
                    allTags = (allTags + newTags)
                }

                for (tag in allTags) {
                    val selected = tag in tags
                    SelectableRecipeTag(tag, selected, onClick = {
                        if (!selected) {
                            tags += tag
                        } else {
                            tags -= tag
                        }
                    })
                }

                NewTagField(newTag) { tag ->
                    tags += tag
                    allTags += tag
                }
            }

            if (editingRecipe == null) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    Tab.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = Tab.entries.size),
                            onClick = { target = option },
                            selected = target == option,
                            label = { Text(stringResource(option.screen.title)) }
                        )
                    }
                }
            }
        }

        HorizontalDivider()

        Button(
            onClick = submit,
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            enabled = enabled
        ) {
            Text(stringResource(if (editingRecipe != null) Res.string.update else Res.string.add))
        }
    }
}

/** Asks for confirmation when the user goes back while there are unsaved changes. */
@Composable
private fun ConfirmDiscardingChanges(hasChanges: Boolean) {
    val navigator = LocalNavigator.current
    var showDialog by remember { mutableStateOf(false) }

    InterceptBack(enabled = hasChanges) { showDialog = true }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            text = { Text(stringResource(Res.string.confirm_discard_changes)) },
            confirmButton = {
                TextButton(onClick = { showDialog = false; navigator.goBack() }) {
                    Text(stringResource(Res.string.discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(Res.string.keep_editing))
                }
            },
        )
    }
}

private fun TextFieldState.toTagOrNull(): String? = text.trim().toString().ifEmpty { null }

@Composable
private fun NewTagField(newTag: TextFieldState, onAdd: (String) -> Unit) {
    Box(modifier = Modifier.padding(6.dp), contentAlignment = CenterStart) {
        BasicTextField(
            state = newTag,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            inputTransformation = remember {
                InputTransformation {
                    val text = asCharSequence().toString()
                    // The sheet separates tags by this character. Spaces are only trimmed when the tag is added, because
                    // trimming while typing would make it impossible to type a tag with several words.
                    val filtered = text.replace(RecipeDto.SEPARATOR_TAGS, "")
                    if (filtered != text) {
                        replace(0, length, filtered)
                        placeCursorBeforeCharAt(filtered.length)
                    }
                }
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = Done),
            onKeyboardAction = KeyboardActionHandler {
                newTag.toTagOrNull()?.let(onAdd)
                newTag.clearText()
            },
        )

        Text(
            text = if (newTag.text.isEmpty()) stringResource(Res.string.new_tag) else "",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
