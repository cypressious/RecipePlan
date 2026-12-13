package de.rakhman.cooking.navigation

import androidx.navigation3.runtime.NavKey
import io.sellmair.evas.State
import io.sellmair.evas.States
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource
import recipeplan.shared.generated.resources.*

/** The navigation destinations. Keys must be serializable so that the back stacks survive process death. */
@Serializable
sealed interface Screen : NavKey {
    val title: StringResource

    @Serializable
    data object Plan : Screen {
        override val title get() = Res.string.plan
    }

    @Serializable
    data object Shop : Screen {
        override val title get() = Res.string.shop
    }

    @Serializable
    data object Recipes : Screen {
        override val title get() = Res.string.recipes
    }

    /**
     * Adds a new recipe, or edits the recipe with [editingRecipeId].
     * [target] is the tab whose list a new recipe is added to by default.
     */
    @Serializable
    data class Add(val target: Tab, val editingRecipeId: Long? = null, val initialData: String? = null) : Screen {
        override val title get() = if (editingRecipeId == null) Res.string.add_recipe else Res.string.edit_recipe
    }

    @Serializable
    data object Settings : Screen {
        override val title get() = Res.string.settings
    }

    @Serializable
    data object Inspiration : Screen {
        override val title get() = Res.string.inspiration
    }
}

/** The top-level destinations shown in the bottom bar. Each tab has its own back stack. */
@Serializable
enum class Tab(val screen: Screen) {
    Plan(Screen.Plan),
    Shop(Screen.Shop),
    Recipes(Screen.Recipes),
}

/**
 * A navigation requested outside the UI, e.g. by the state handling or an Android intent.
 * `App` pushes [screen] onto the current back stack and resets this state to null.
 */
class NavigationRequest(val screen: Screen) : State {
    companion object Key : State.Key<NavigationRequest?> {
        override val default: NavigationRequest? get() = null
    }
}

/** Opens the Add screen prefilled with [sharedText], e.g. text shared from another app. */
fun States.requestAddSharedText(sharedText: String) {
    setState(NavigationRequest, NavigationRequest(Screen.Add(Tab.Recipes, initialData = sharedText)))
}
