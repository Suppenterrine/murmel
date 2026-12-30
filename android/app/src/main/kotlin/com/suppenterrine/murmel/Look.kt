package com.suppenterrine.murmel

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration

/** Hell oder dunkel gilt damit für App, Knopf und Tastatur zugleich. */
fun applyTheme(context: Context, theme: Theme) {
    context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
        when (theme) {
            Theme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
            Theme.DARK -> UiModeManager.MODE_NIGHT_YES
        },
    )
}

fun Accent.color(context: Context): Int {
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return if (night == Configuration.UI_MODE_NIGHT_YES) dark else light
}
