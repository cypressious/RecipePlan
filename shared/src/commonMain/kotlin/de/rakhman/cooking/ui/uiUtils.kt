package de.rakhman.cooking.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import io.sellmair.evas.Event
import io.sellmair.evas.compose.eventsOrThrow
import kotlin.random.Random

@Composable
inline fun <reified T : Event> CollectEvents(noinline cb: suspend (T) -> Unit) {
    val events = eventsOrThrow()
    LaunchedEffect(true) {
        events.events(T::class).collect(cb)
    }
}

/** The source of randomness of the UI, e.g. for the inspiration suggestions. Tests provide a seeded one. */
val LocalRandom = staticCompositionLocalOf<Random> { Random }
