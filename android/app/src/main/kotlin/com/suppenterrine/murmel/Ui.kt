package com.suppenterrine.murmel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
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
        when (Page.entries[page]) {
            Page.HOME -> HomeScreen(state, actions, padding) { page = Page.MODELS.ordinal }
            Page.MODELS -> ModelsScreen(state, settings, change, actions, padding)
            Page.SETTINGS -> SettingsScreen(state, settings, change, padding)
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

/** Das Bildzeichen, nachgezeichnet aus src/components/icons/MurmelHand.tsx. */
@Composable
fun Marble(size: Dp) = Canvas(Modifier.size(size)) {
    scale(this.size.width / 128f, pivot = Offset.Zero) {
        val ink = Color(0xFF141410)
        val center = Offset(64f, 64f)
        drawCircle(
            Brush.radialGradient(
                0f to Color.White,
                0.42f to Color(0xFFFAF8F3),
                0.78f to Color(0xFFDDD7C8),
                1f to Color(0xFFB9B1A0),
                center = Offset(47f, 41f),
                radius = 81f,
            ),
            52f,
            center,
        )
        drawPath(
            Path().apply {
                moveTo(100.8f, 27.2f)
                cubicTo(58f, 34f, 62f, 87f, 27.2f, 100.8f)
                cubicTo(70f, 94f, 66f, 41f, 100.8f, 27.2f)
                close()
            },
            ink,
        )
        drawOval(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.95f), Color.Transparent),
                center = Offset(44f, 40f),
                radius = 17f,
            ),
            Offset(25f, 27f),
            Size(38f, 26f),
        )
        drawCircle(
            Brush.radialGradient(
                0.82f to Color.Transparent,
                1f to ink.copy(alpha = 0.3f),
                center = center,
                radius = 52f,
            ),
            52f,
            center,
        )
    }
}
