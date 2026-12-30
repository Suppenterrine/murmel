package com.suppenterrine.murmel

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun megabytes(bytes: Long): String = "%d MB".format(bytes / 1_000_000)

@Composable
fun ModelsScreen(
    state: AppState,
    settings: Settings,
    change: (Settings) -> Unit,
    actions: Actions,
    padding: PaddingValues,
) {
    var deleting by remember { mutableStateOf<SpeechModel?>(null) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Title(stringResource(R.string.page_models))
        Text(
            stringResource(R.string.models_lead, "%.1f GB".format(state.freeBytes / 1e9)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SpeechModel.all.forEach { model ->
            ModelCard(
                model = model,
                download = state.models[model.id] ?: ModelStore.State.Missing,
                active = state.active == model,
                fits = state.freeBytes > model.bytes + RESERVE,
                select = { change(settings.copy(model = model.id)) },
                load = { actions.download(model) },
                delete = { deleting = model },
                cancel = { actions.delete(model) },
            )
        }
        Spacer(Modifier.height(12.dp))
    }
    deleting?.let { model ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_title, model.name)) },
            text = { Text(stringResource(R.string.delete_text, megabytes(model.bytes))) },
            confirmButton = {
                TextButton({
                    actions.delete(model)
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** So viel soll nach einem Download mindestens frei bleiben. */
private const val RESERVE = 200_000_000L

@Composable
private fun ModelCard(
    model: SpeechModel,
    download: ModelStore.State,
    active: Boolean,
    fits: Boolean,
    select: () -> Unit,
    load: () -> Unit,
    delete: () -> Unit,
    cancel: () -> Unit,
) {
    val outline = if (active) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
    } else {
        Modifier
    }
    Panel(outline) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(model.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            if (model == SpeechModel.default) Badge(stringResource(R.string.badge_recommended))
            if (model.live) Badge(stringResource(R.string.badge_live))
        }
        Text(
            stringResource(model.description),
            Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Score(stringResource(R.string.speed), model.speed)
        Score(stringResource(R.string.accuracy), model.accuracy)
        Text(
            stringResource(R.string.model_facts, megabytes(model.bytes), model.languageCount),
            Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        DownloadStatus(download)
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (download) {
                ModelStore.State.Ready -> {
                    if (active) {
                        Text(
                            stringResource(R.string.active),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        Button(select) { Text(stringResource(R.string.use)) }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(delete) {
                        Icon(
                            painterResource(R.drawable.ic_delete),
                            stringResource(R.string.delete),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ModelStore.State.Missing, ModelStore.State.Failed ->
                    if (fits) {
                        OutlinedButton(load) { Text(stringResource(R.string.download)) }
                    } else {
                        Text(stringResource(R.string.no_space), color = MaterialTheme.colorScheme.error)
                    }
                ModelStore.State.Verifying -> Unit
                else -> TextButton(cancel) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

@Composable
private fun Badge(text: String) = Text(
    text,
    Modifier
        .padding(start = 6.dp)
        .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
        .padding(horizontal = 8.dp, vertical = 2.dp),
    color = MaterialTheme.colorScheme.primary,
    fontSize = 12.sp,
)

@Composable
private fun Score(label: String, value: Int) = Row(
    Modifier.padding(top = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.width(96.dp), fontSize = 13.sp)
    LinearProgressIndicator(
        { value / 100f },
        Modifier.weight(1f),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        drawStopIndicator = {},
    )
}
