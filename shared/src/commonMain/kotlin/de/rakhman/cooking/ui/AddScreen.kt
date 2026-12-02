package de.rakhman.cooking.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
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
import de.rakhman.cooking.events.AddEvent
import de.rakhman.cooking.events.NotificationEvent
import de.rakhman.cooking.events.UpdateEvent
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import de.rakhman.cooking.states.ScreenState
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

val allTargets = listOf(ScreenState.Plan, ScreenState.Shop, ScreenState.Recipes)

@Composable
fun AddScreen(modifier: Modifier, editingRecipe: RecipeDto?, initialData: String?) {
    val composeValue = ScreenState.composeValue()
    var target by remember { mutableStateOf((composeValue as? Add)?.target ?: ScreenState.Recipes) }
    var tags by remember { mutableStateOf(editingRecipe?.tags ?: emptySet()) }

    Column(modifier.fillMaxSize()) {
        var title by remember { mutableStateOf(editingRecipe?.title ?: "") }
        var url by remember {
            mutableStateOf(
                editingRecipe?.url ?: initialData?.let { urlRegex.find(it) }?.value ?: ""
            )
        }
        LaunchedEffect(url) {
            if (title.isNotEmpty() || url.isEmpty()) return@LaunchedEffect
            withContext(Dispatchers.IO) {
                try {
                    val doc = Ksoup.parseGetRequest(url)
                    title = doc.title()
                } catch (e: Exception) {
                    if (e is CancellationException) {
                        ensureActive()
                    }
                    e.printStackTrace()
                }
            }
        }
        val enabled = title.isNotBlank() && (url.isBlank() || url.matches(urlRegex))
        val submit = EvasLaunching {
            if (editingRecipe != null) {
                NotificationEvent(getString(Res.string.recipe_saved, title.trim())).emitAsync()
                UpdateEvent(editingRecipe.id, title.trim(), url, tags).emitAsync()
            } else {
                NotificationEvent(getString(Res.string.recipe_added, title.trim())).emitAsync()
                AddEvent(title.trim(), url.ifBlank { null }, tags, target).emitAsync()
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
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                keyboardOptions = KeyboardOptions(imeAction = Done),
                keyboardActions = KeyboardActions(
                    onDone = { if (enabled) submit() }),
            )

            FlowRow(
                modifier = Modifier.padding(bottom = 14.dp),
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
                    RecipeTag(tag, selected, clickable = true, onClick = {
                        if (!selected) {
                            tags += tag
                        } else {
                            tags -= tag
                        }
                    })
                }

                NewTagField { newTag ->
                    tags += newTag
                    allTags += newTag
                }
            }

            if (editingRecipe == null) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    allTargets.forEachIndexed { index, option ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = allTargets.size),
                            onClick = { target = option },
                            selected = target == option,
                            label = { Text(stringResource(option.title)) }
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

@Composable
private fun NewTagField(cb: (String) -> Unit) {
    Box(modifier = Modifier.padding(6.dp), contentAlignment = CenterStart) {
        val newTag = rememberTextFieldState()
        BasicTextField(
            state = newTag,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            inputTransformation = remember {
                InputTransformation {
                    val text = asCharSequence().toString()
                    val filtered = text.trim().replace(";", "")
                    if (filtered != text) {
                        replace(0, length, filtered)
                        placeCursorBeforeCharAt(filtered.length)
                    }
                }
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = Done),
            onKeyboardAction = KeyboardActionHandler {
                cb(newTag.text.toString())
                newTag.clearText()
            },
        )

        Text(
            text = if (newTag.text.isBlank()) stringResource(Res.string.new_tag) else "",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
