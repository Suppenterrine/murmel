package com.suppenterrine.murmel

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

interface Actions {
    fun allowMicrophone()
    fun enableButton()
    fun download(model: SpeechModel)
    fun delete(model: SpeechModel)
}

/** Die Schrift der Wortmarke, wie auf der Startseite der Desktop-App. */
val Fraunces = FontFamily(
    Font(R.font.fraunces, FontWeight.SemiBold),
    Font(R.font.fraunces_italic, FontWeight.Normal, FontStyle.Italic),
)

@Composable
fun MurmelTheme(accent: Accent, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val background = colorResource(R.color.background)
    val card = colorResource(R.color.key)
    val text = colorResource(R.color.text)
    val dim = colorResource(R.color.text_dim)
    val tone = Color(if (dark) accent.dark else accent.light)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = tone,
            onPrimary = if (dark) Color(0xFF141410) else Color(0xFFFDFBF7),
            secondaryContainer = tone.copy(alpha = 0.2f),
            onSecondaryContainer = text,
            background = background,
            onBackground = text,
            surface = background,
            onSurface = text,
            surfaceVariant = card,
            onSurfaceVariant = dim,
            surfaceContainer = card,
            surfaceContainerHigh = card,
            surfaceContainerHighest = card,
            outline = dim,
            outlineVariant = dim.copy(alpha = 0.3f),
            error = colorResource(R.color.error),
        ),
        content = content,
    )
}

private enum class Page(val label: Int, val icon: Int) {
    HOME(R.string.page_home, R.drawable.ic_home),
    MODELS(R.string.page_models, R.drawable.ic_models),
    SETTINGS(R.string.page_settings, R.drawable.ic_settings),
}

@Composable
fun MurmelApp(state: AppState, settings: Settings, change: (Settings) -> Unit, actions: Actions) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                Page.entries.forEach {
                    NavigationBarItem(
                        selected = page == it.ordinal,
                        onClick = { page = it.ordinal },
                        icon = { Icon(painterResource(it.icon), null) },
                        label = { Text(stringResource(it.label)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        // Auf Tablets bleiben die Zeilen lesbar kurz.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 640.dp)) {
                when (Page.entries[page]) {
                    Page.HOME -> HomeScreen(state, actions, padding) { page = Page.MODELS.ordinal }
                    Page.MODELS -> ModelsScreen(state, settings, change, actions, padding)
                    Page.SETTINGS -> SettingsScreen(state, settings, change, padding)
                }
            }
        }
    }
}

@Composable
fun Title(text: String) = Text(
    text,
    Modifier.padding(top = 24.dp, bottom = 4.dp),
    style = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.SemiBold, fontSize = 32.sp),
    color = MaterialTheme.colorScheme.onBackground,
)

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(16.dp),
    content = content,
)

/** Das Logo. Antippen lässt das Band einmal um die Murmel laufen. */
@Composable
fun Marble(size: Dp) = AndroidView(
    factory = { context ->
        val marble = MarbleDrawable()
        View(context).apply {
            background = marble
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnClickListener { marble.spin() }
            marble.spin()
        }
    },
    modifier = Modifier.size(size),
)
