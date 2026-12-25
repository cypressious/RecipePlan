package de.rakhman.cooking.events

import de.rakhman.cooking.states.PlanChange
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.navigation.Tab
import io.sellmair.evas.Event

object ReloadEvent : Event

class DeleteEvent(val id: Long) : Event

class AddToPlanEvent(val id: Long, val notify: Boolean = true) : Event

class AddToShopEvent(val id: Long, val notify: Boolean = true) : Event

class RemoveFromPlanEvent(val id: Long, val cooked: Boolean) : Event

class RemoveFromShopEvent(val id: Long) : Event

object TransferAllToPlanEvent : Event

class UndoPlanChangeEvent(val change: PlanChange) : Event

class AddEvent(val title: String, val url: String?, val tags: Set<String>, val target: Tab) : Event

class UpdateEvent(val id: Long, val title: String, val url: String?, val tags: Set<String>) : Event

class ErrorEvent(val e: Exception) : Event

class NotificationEvent(val message: String, val undoEvent: UndoPlanChangeEvent? = null) : Event

class DeleteRequestEvent(val recipe: RecipeDto) : Event

class SpreadsheetIdChangedEvent(val id: String?) : Event

object CreateSpreadsheetEvent : Event

/** Requests showing Google's sign-in prompt again. Only used on Android. */
object SignInEvent : Event

/** The user clicked [tab] in the bottom bar. */
class ChangeScreenEvent(val tab: Tab) : Event

/** Requests converting the Instagram post at [instagramUrl] to a Google Doc named [title] (may be blank). */
class ConvertInstagramToDocEvent(val instagramUrl: String, val title: String) : Event

/** Result of a [ConvertInstagramToDocEvent]. [docUrl] is null if the conversion failed. */
class InstagramConvertedEvent(val instagramUrl: String, val docUrl: String?, val docTitle: String?) : Event
