package com.naveenapps.expensemanager.automation

import android.content.Context

class AutomationPreferences(context: Context) {
    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = preferences.getBoolean(KEY_ENABLED, true)
        set(value) = preferences.edit().putBoolean(KEY_ENABLED, value).apply()

    companion object {
        private const val FILE_NAME = "finzy_automation"
        private const val KEY_ENABLED = "automatic_tracking_enabled"
    }
}
