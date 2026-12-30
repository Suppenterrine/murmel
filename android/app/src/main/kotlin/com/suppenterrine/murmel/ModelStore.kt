package com.suppenterrine.murmel

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * Lädt Sprachmodelle über den DownloadManager des Systems: Der läuft weiter,
 * wenn Murmel geschlossen wird, und setzt nach Verbindungsabbrüchen fort.
 *
 * Eine Datei gilt erst als vorhanden, wenn ihre Prüfsumme stimmt. Bis dahin
 * heißt sie `*.part`. Alle Funktionen laufen auf dem Hauptthread, außer
 * [isReady], [file] und [active].
 */
object ModelStore {
    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object WaitingForNetwork : State
        data object Verifying : State
        data object Failed : State
        data object Ready : State
    }

    private val main = Handler(Looper.getMainLooper())
    private val verifying = mutableSetOf<String>()
    private val failed = mutableSetOf<String>()

    fun file(context: Context, model: SpeechModel, name: String) = File(directory(context, model), name)

    private fun partial(context: Context, model: SpeechModel, name: String) =
        file(context, model, "$name.part")

    private fun directory(context: Context, model: SpeechModel) =
        File(checkNotNull(context.getExternalFilesDir(null)) { "Kein Speicher" }, model.id)

    private fun missing(context: Context, model: SpeechModel) =
        model.parts.filter { file(context, model, it.name).length() != it.size }

    fun isReady(context: Context, model: SpeechModel) = missing(context, model).isEmpty()

    /** Das gewählte Modell, ersatzweise irgendein geladenes. Null: noch keins da. */
    fun active(context: Context): SpeechModel? {
        val chosen = Settings.load(context).model
        return SpeechModel.all.sortedByDescending { it.id == chosen }
            .firstOrNull { isReady(context, it) }
    }

    fun freeBytes(context: Context): Long =
        context.getExternalFilesDir(null)?.usableSpace ?: 0

    /** Startet, was noch fehlt. Bereits geprüfte Dateien werden nicht erneut geladen. */
    fun download(context: Context, model: SpeechModel) {
        failed -= model.id
        val manager = context.getSystemService(DownloadManager::class.java)
        directory(context, model).mkdirs()
        val edit = prefs(context).edit()
        for (part in missing(context, model)) {
            forget(context, model, part, manager)
            val request = DownloadManager.Request(Uri.parse(model.baseUrl + part.name))
                .setTitle("Murmel: ${model.name}")
                .setAllowedOverMetered(false)
                .setAllowedOverRoaming(false)
                .setDestinationUri(Uri.fromFile(partial(context, model, part.name)))
            edit.putLong(key(model, part), manager.enqueue(request))
        }
        edit.apply()
    }

    /** Bricht einen laufenden Download ab und entfernt alles, was schon da ist. */
    fun delete(context: Context, model: SpeechModel) {
        failed -= model.id
        val manager = context.getSystemService(DownloadManager::class.java)
        val edit = prefs(context).edit()
        for (part in model.parts) {
            forget(context, model, part, manager)
            edit.remove(key(model, part))
        }
        edit.apply()
        directory(context, model).deleteRecursively()
    }

    private fun forget(context: Context, model: SpeechModel, part: SpeechModel.Part, manager: DownloadManager) {
        prefs(context).getLong(key(model, part), -1).takeIf { it >= 0 }?.let { manager.remove(it) }
        partial(context, model, part.name).delete()
    }

    /**
     * Aktueller Stand. Stößt nebenbei die Prüfung an, sobald alles geladen ist,
     * auch wenn Murmel zwischendurch beendet war.
     */
    fun poll(context: Context, model: SpeechModel): State {
        if (model.id in verifying) return State.Verifying
        val missing = missing(context, model)
        if (missing.isEmpty()) return State.Ready
        if (model.id in failed) return State.Failed

        val ids = missing.map { prefs(context).getLong(key(model, it), -1) }
        if (ids.any { it < 0 }) return State.Missing

        var bytes = 0L
        var waiting = false
        var finished = 0
        var seen = 0
        context.getSystemService(DownloadManager::class.java)
            .query(DownloadManager.Query().setFilterById(*ids.toLongArray()))
            .use { row ->
                val status = row.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                val soFar = row.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                while (row.moveToNext()) {
                    seen++
                    bytes += row.getLong(soFar).coerceAtLeast(0)
                    when (row.getInt(status)) {
                        DownloadManager.STATUS_FAILED -> return State.Failed
                        DownloadManager.STATUS_PAUSED -> waiting = true
                        DownloadManager.STATUS_SUCCESSFUL -> finished++
                    }
                }
            }
        // In der Download-App abgebrochen: Der Eintrag ist dann einfach weg.
        if (seen < missing.size) return State.Missing
        if (finished == missing.size) {
            verify(context.applicationContext, model, missing)
            return State.Verifying
        }
        if (waiting) return State.WaitingForNetwork
        return State.Downloading(bytes.toFloat() / missing.sumOf { it.size })
    }

    private fun verify(context: Context, model: SpeechModel, missing: List<SpeechModel.Part>) {
        verifying += model.id
        thread(name = "murmel-verify") {
            val ok = runCatching {
                missing.all { part ->
                    val partial = partial(context, model, part.name)
                    sha256(partial) == part.sha256 &&
                        partial.renameTo(file(context, model, part.name))
                }
            }.onFailure { Log.e("Murmel", "Prüfung fehlgeschlagen", it) }.getOrDefault(false)
            main.post {
                verifying -= model.id
                if (!ok) failed += model.id
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun key(model: SpeechModel, part: SpeechModel.Part) = "${model.id}/${part.name}"

    private fun prefs(context: Context) =
        context.getSharedPreferences("downloads", Context.MODE_PRIVATE)
}
