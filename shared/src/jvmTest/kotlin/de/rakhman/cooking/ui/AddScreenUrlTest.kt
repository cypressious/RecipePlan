package de.rakhman.cooking.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import de.rakhman.cooking.events.ConvertInstagramToDocEvent
import de.rakhman.cooking.events.InstagramConvertedEvent
import de.rakhman.cooking.html
import de.rakhman.cooking.navigation.NavigationRequest
import de.rakhman.cooking.navigation.Screen
import de.rakhman.cooking.navigation.Tab
import de.rakhman.cooking.states.RecipesState
import de.rakhman.cooking.withServer
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import io.sellmair.evas.emit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import recipeplan.shared.generated.resources.*
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals

private const val INSTAGRAM_URL = "https://www.instagram.com/reel/ABC/"
private const val DOC_URL = "https://docs.google.com/document/d/abc/edit"

/** Tests what the Add screen does with the URL: loading the page's title and converting Instagram posts. */
class AddScreenUrlTest {
    private val events = Events()
    private val conversions = CopyOnWriteArrayList<ConvertInstagramToDocEvent>()

    private fun string(resource: StringResource) = runBlocking { getString(resource) }

    private fun ComposeUiTest.setUp(sharedText: String) {
        val states = States()
        states.setState(RecipesState, RecipesState.Success(emptyList(), plan = emptyList(), shop = emptyList()))
        states.setState(NavigationRequest, NavigationRequest(Screen.Add(Tab.Recipes, initialData = sharedText)))
        setContent {
            installEvas(events, states) {
                CollectEvents<ConvertInstagramToDocEvent> { conversions += it }
                App()
            }
        }
    }

    private fun ComposeUiTest.field(label: StringResource) = onNode(hasSetTextAction() and hasText(string(label)))
    private fun ComposeUiTest.convertButton() = onNodeWithText(string(Res.string.convert_to_google_doc))
    private fun ComposeUiTest.addButton() = onNode(hasText(string(Res.string.add)) and hasClickAction())

    private fun ComposeUiTest.startConverting() {
        convertButton().performClick()
        waitUntil { conversions.isNotEmpty() }
        onNodeWithText(string(Res.string.converting_to_google_doc)).assertIsNotEnabled()
        addButton().assertIsNotEnabled()
    }

    private fun ComposeUiTest.finishConverting(docUrl: String?) {
        // Emitting waits for the UI, so it must not block the UI's thread.
        val emitting = CoroutineScope(Dispatchers.Default + events).launch {
            InstagramConvertedEvent(INSTAGRAM_URL, docUrl, "Soup").emit()
        }
        waitUntil { emitting.isCompleted }
        waitForIdle()
    }

    private fun page(title: String) = "<html><head><title>$title</title></head></html>"

    @Test
    fun loadsTheTitleOfASharedPage() = withServer({ it.html(page("Soup")) }) { baseUrl ->
        runComposeUiTest {
            setUp("Look at this: $baseUrl/recipe")
            waitUntil(timeoutMillis = 10_000) {
                field(Res.string.title).fetchSemanticsNode().config[SemanticsProperties.EditableText].text == "Soup"
            }
            field(Res.string.url).assertTextContains("$baseUrl/recipe")
        }
    }

    @Test
    fun keepsATitleEnteredWhileThePageIsLoading() {
        val requested = CountDownLatch(1)
        val titleEntered = CountDownLatch(1)
        withServer({ exchange ->
            requested.countDown()
            titleEntered.await(10, TimeUnit.SECONDS)
            exchange.html(page("Page title"))
        }) { baseUrl ->
            runComposeUiTest {
                setUp("$baseUrl/recipe")
                waitUntil(timeoutMillis = 10_000) { requested.count == 0L }
                field(Res.string.title).performTextInput("My title")
                titleEntered.countDown()

                // Nothing shows that the page was loaded, so give it some time.
                repeat(20) {
                    Thread.sleep(50)
                    waitForIdle()
                    field(Res.string.title).assertTextContains("My title")
                }
            }
        }
    }

    @Test
    fun convertsAnInstagramPost() = runComposeUiTest {
        setUp(INSTAGRAM_URL)
        startConverting()
        assertEquals(INSTAGRAM_URL to "", conversions.single().let { it.instagramUrl to it.title })

        finishConverting(DOC_URL)
        field(Res.string.url).assertTextContains(DOC_URL)
        field(Res.string.title).assertTextContains("Soup")
        convertButton().assertDoesNotExist()
        addButton().assertIsEnabled()
    }

    @Test
    fun convertingKeepsAnEnteredTitle() = runComposeUiTest {
        setUp(INSTAGRAM_URL)
        field(Res.string.title).performTextInput("My title")
        startConverting()
        assertEquals("My title", conversions.single().title)

        finishConverting(DOC_URL)
        field(Res.string.url).assertTextContains(DOC_URL)
        field(Res.string.title).assertTextContains("My title")
    }

    @Test
    fun convertingKeepsAUrlChangedInTheMeantime() = runComposeUiTest {
        setUp(INSTAGRAM_URL)
        startConverting()
        val otherUrl = "https://www.instagram.com/reel/OTHER/"
        field(Res.string.url).performTextReplacement(otherUrl)

        finishConverting(DOC_URL)
        field(Res.string.url).assertTextContains(otherUrl)
        convertButton().assertIsEnabled()
    }

    @Test
    fun conversionCanBeRetriedIfItFailed() = runComposeUiTest {
        setUp(INSTAGRAM_URL)
        startConverting()
        finishConverting(docUrl = null)

        field(Res.string.url).assertTextContains(INSTAGRAM_URL)
        convertButton().assertIsEnabled()
    }
}
