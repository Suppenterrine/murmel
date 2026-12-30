package com.suppenterrine.murmel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(state: AppState, actions: Actions, padding: PaddingValues, openModels: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .imePadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        Marble(91.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.home_headline),
            style = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.SemiBold, fontSize = 32.sp),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.home_lead),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 16.sp,
            lineHeight = 23.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (state.ready) Ready(checkNotNull(state.active), openModels) else Setup(state, actions)
        Spacer(Modifier.height(12.dp))
        TryField()
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.home_privacy),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            lineHeight = 21.sp,
        )
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.home_motto),
            style = TextStyle(fontFamily = Fraunces, fontStyle = FontStyle.Italic, fontSize = 15.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Ready(model: SpeechModel, openModels: () -> Unit) = Panel(Modifier.clickable(onClick = openModels)) {
    Text(stringResource(R.string.ready), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.ready_how), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    Text(
        stringResource(R.string.ready_model, model.name),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun Setup(state: AppState, actions: Actions) = Panel {
    val model = SpeechModel.default
    val download = state.models[model.id] ?: ModelStore.State.Missing
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) ButtonConsent({ asking = false }, actions::enableButton)
    Text(stringResource(R.string.setup), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
    Step(state.microphone, stringResource(R.string.step_mic), stringResource(R.string.step_mic_do), actions::allowMicrophone)
    Step(
        state.active != null,
        stringResource(R.string.step_model),
        stringResource(R.string.download_size, megabytes(model.bytes)),
        { actions.download(model) }.takeIf {
            download == ModelStore.State.Missing || download == ModelStore.State.Failed
        },
    )
    if (state.active == null) DownloadStatus(download)
    Step(state.button, stringResource(R.string.step_button), stringResource(R.string.step_button_do), { asking = true })
    if (!state.button) {
        Text(
            stringResource(R.string.step_button_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
    }
}

/**
 * Google Play verlangt diese Aufklärung samt Zustimmung, bevor eine App zu den
 * Bedienungshilfen schickt. Danebentippen gilt deshalb nicht als Zustimmung.
 */
@Composable
private fun ButtonConsent(close: () -> Unit, agree: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text(stringResource(R.string.consent_title)) },
    text = { Text(stringResource(R.string.consent_text), Modifier.verticalScroll(rememberScrollState())) },
    confirmButton = { TextButton({ close(); agree() }) { Text(stringResource(R.string.consent_yes)) } },
    dismissButton = { TextButton(close) { Text(stringResource(R.string.consent_no)) } },
)

@Composable
private fun Step(done: Boolean, label: String, action: String, onClick: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().padding(top = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(
        label,
        Modifier.weight(1f),
        color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
    if (done) {
        Icon(
            painterResource(R.drawable.ic_check),
            stringResource(R.string.done),
            Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    } else if (onClick != null) {
        Button(onClick) { Text(action) }
    }
}

/** Fortschritt oder Hinweis zu einem Download; leer, wenn es nichts zu sagen gibt. */
@Composable
fun DownloadStatus(state: ModelStore.State) {
    val text = when (state) {
        is ModelStore.State.Downloading ->
            stringResource(R.string.downloading, (state.fraction * 100).toInt())
        ModelStore.State.WaitingForNetwork -> stringResource(R.string.waiting_for_wifi)
        ModelStore.State.Verifying -> stringResource(R.string.verifying)
        ModelStore.State.Failed -> stringResource(R.string.download_failed)
        ModelStore.State.Missing, ModelStore.State.Ready -> return
    }
    Column(Modifier.padding(top = 10.dp)) {
        when (state) {
            is ModelStore.State.Downloading ->
                LinearProgressIndicator({ state.fraction }, Modifier.fillMaxWidth())
            ModelStore.State.Verifying -> LinearProgressIndicator(Modifier.fillMaxWidth())
            else -> Unit
        }
        Text(
            text,
            Modifier.padding(top = 6.dp),
            color = if (state == ModelStore.State.Failed) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun TryField() {
    var text by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        text,
        { text = it },
        Modifier
            .fillMaxWidth()
            .semantics { testTagsAsResourceId = true }
            .testTag("try_field"),
        placeholder = { Text(stringResource(R.string.try_here)) },
        shape = RoundedCornerShape(16.dp),
        minLines = 2,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
    )
}
