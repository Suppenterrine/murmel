package com.suppenterrine.murmel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun SettingsScreen(
    state: AppState,
    settings: Settings,
    change: (Settings) -> Unit,
    padding: PaddingValues,
) {
    val model = state.active
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Title(stringResource(R.string.page_settings))

        Section(R.string.section_dictation) {
            Toggle(
                R.string.live,
                if (model?.live == true) R.string.live_hint else R.string.live_unavailable,
                settings.live && model?.live == true,
                enabled = model?.live == true,
            ) { change(settings.copy(live = it)) }

            val languages = model?.languages.orEmpty()
            Label(R.string.language, if (languages.isEmpty()) R.string.language_automatic else R.string.language_hint)
            if (languages.isNotEmpty()) {
                val here = LocalConfiguration.current.locales[0]
                Choices(
                    listOf(Settings.AUTO) + languages,
                    settings.language.takeIf { it in languages } ?: Settings.AUTO,
                    {
                        if (it == Settings.AUTO) stringResource(R.string.automatic)
                        else Locale.forLanguageTag(it).getDisplayLanguage(here)
                    },
                ) { change(settings.copy(language = it)) }
            }

            Label(R.string.unload, R.string.unload_hint)
            Choices(
                listOf(1, 5, 30),
                settings.unloadMinutes,
                { stringResource(R.string.minutes, it) },
            ) { change(settings.copy(unloadMinutes = it)) }
        }

        Section(R.string.section_button) {
            Label(R.string.button_size)
            Choices(
                ButtonSize.entries,
                settings.buttonSize,
                {
                    stringResource(
                        when (it) {
                            ButtonSize.SMALL -> R.string.small
                            ButtonSize.MEDIUM -> R.string.medium
                            ButtonSize.LARGE -> R.string.large
                        },
                    )
                },
            ) { change(settings.copy(buttonSize = it)) }
            Toggle(R.string.button_color, R.string.button_color_hint, settings.colorfulButton) {
                change(settings.copy(colorfulButton = it))
            }
            Toggle(R.string.vibrate, null, settings.vibrate) { change(settings.copy(vibrate = it)) }
        }

        Section(R.string.section_look) {
            Label(R.string.theme)
            Choices(
                Theme.entries,
                settings.theme,
                {
                    stringResource(
                        when (it) {
                            Theme.SYSTEM -> R.string.theme_system
                            Theme.LIGHT -> R.string.theme_light
                            Theme.DARK -> R.string.theme_dark
                        },
                    )
                },
            ) { change(settings.copy(theme = it)) }
            Label(R.string.accent)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Accent.entries.forEach { accent ->
                    Swatch(accent, settings.accent == accent) { change(settings.copy(accent = accent)) }
                }
            }
        }

        Text(
            stringResource(R.string.credits, BuildConfig.VERSION_NAME) + "\n\n" +
                SpeechModel.all.joinToString("\n") { "${it.name}: ${it.license}" },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) = Panel {
    Text(
        stringResource(title),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
    )
    content()
}

@Composable
private fun Label(title: Int, hint: Int? = null) = Column(Modifier.padding(top = 14.dp)) {
    Text(stringResource(title), fontSize = 16.sp)
    if (hint != null) Hint(hint)
}

@Composable
private fun Hint(text: Int) = Text(
    stringResource(text),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize = 13.sp,
    lineHeight = 18.sp,
)

@Composable
private fun Toggle(
    title: Int,
    hint: Int?,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .padding(top = 14.dp)
        .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(stringResource(title), fontSize = 16.sp)
        if (hint != null) Hint(hint)
    }
    Switch(checked, null, enabled = enabled)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach {
            FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) })
        }
    }

@Composable
private fun Swatch(accent: Accent, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(
        when (accent) {
            Accent.RUST -> R.string.accent_rust
            Accent.OCHRE -> R.string.accent_ochre
            Accent.MOSS -> R.string.accent_moss
            Accent.LAKE -> R.string.accent_lake
            Accent.PLUM -> R.string.accent_plum
        },
    )
    val ring = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .border(2.dp, ring, CircleShape)
            .padding(6.dp)
            .background(Color(if (isSystemInDarkTheme()) accent.dark else accent.light), CircleShape),
    )
}
