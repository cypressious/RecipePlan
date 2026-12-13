package de.rakhman.cooking.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import androidx.compose.ui.unit.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ListItemSwipeToDismissBoxTest {
    private lateinit var listState: LazyListState
    private val states = mutableMapOf<Int, SwipeToDismissBoxState>()
    private var touchSlop = 0f

    private fun ComposeUiTest.setUp() {
        setContent {
            touchSlop = LocalViewConfiguration.current.touchSlop
            listState = rememberLazyListState()
            LazyColumn(state = listState, modifier = Modifier.size(400.dp, 600.dp).testTag("list")) {
                items(100, key = { it }) { i ->
                    val state = rememberSwipeToDismissBoxState()
                    states[i] = state
                    ListItemSwipeToDismissBox(state, backgroundContent = {}, onDismiss = {}) {
                        Text("Item $i", Modifier.fillMaxWidth().height(60.dp))
                    }
                }
            }
        }
    }

    /** Moves the pointer slowly at [angle] degrees above the horizontal, to the right. */
    private fun TouchInjectionScope.slowDrag(angle: Int, distance: Float) {
        val rad = angle * PI / 180
        repeat(distance.toInt()) {
            moveBy(Offset(cos(rad).toFloat(), -sin(rad).toFloat()), delayMillis = 16)
        }
    }

    private fun swipeOffsets() =
        states.mapValues { runCatching { it.value.requireOffset() }.getOrDefault(0f) }.filterValues { it != 0f }

    @Test
    fun dragThatStartsFlatAndTurnsSteepScrollsTheList() = runComposeUiTest {
        setUp()
        onNodeWithTag("list").performTouchInput {
            down(Offset(100f, 500f))
            // A plain SwipeToDismissBox would start swiping during this first part.
            slowDrag(angle = 15, distance = 1.5f * touchSlop)
            slowDrag(angle = 70, distance = 300f)
        }

        assertEquals(emptyMap(), swipeOffsets())
        assertNotEquals(0, listState.firstVisibleItemIndex)
    }

    @Test
    fun horizontalDragSwipesTheItem() = runComposeUiTest {
        setUp()
        onNodeWithTag("list").performTouchInput {
            down(Offset(100f, 500f))
            slowDrag(angle = 10, distance = 300f)
        }

        assertTrue(swipeOffsets().values.single() > 0f)
        assertEquals(0, listState.firstVisibleItemIndex)
        assertEquals(0, listState.firstVisibleItemScrollOffset)
    }
}
