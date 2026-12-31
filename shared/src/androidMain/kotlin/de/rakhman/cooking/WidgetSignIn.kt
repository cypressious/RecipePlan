package de.rakhman.cooking

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

private const val KEY_SIGN_IN_REQUIRED = "sign_in_required"

private val Context.widgetPreferences: SharedPreferences
    get() = getSharedPreferences("widget", Context.MODE_PRIVATE)

internal val Context.isWidgetSignInRequired: Boolean
    get() = widgetPreferences.getBoolean(KEY_SIGN_IN_REQUIRED, false)

/** Shows or hides the widget's hint that the user has to sign in again for its recipes to be updated. */
context(context: Context)
suspend fun setWidgetSignInRequired(required: Boolean) {
    if (context.isWidgetSignInRequired == required) return
    context.widgetPreferences.edit { putBoolean(KEY_SIGN_IN_REQUIRED, required) }
    updateWidget(context)
}
