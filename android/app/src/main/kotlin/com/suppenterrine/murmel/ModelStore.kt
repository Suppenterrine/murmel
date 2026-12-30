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
 * Lädt das Sprachmodell über den DownloadManager des Systems: Der läuft weiter,
 * wenn Murmel geschlossen wird, und setzt nach Verbindungsabbrüchen fort.
 *
 * Eine Datei gilt erst als vorhanden, wenn ihre Prüfsumme stimmt. Bis dahin
 * heißt sie `*.part`.
 */
object ModelStore {
    class Part(val name: String, val size: Long, val sha256: String)

    // Auf einen Commit festgenagelt, damit die Prüfsummen dauerhaft passen.
    private const val BASE_URL =
        "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/" +
            "resolve/1b9656b62082e659d631466eedad15e7fa75b2e0/"

    val parts = listOf(
        Part("encoder.int8.onnx", 653_312_901, "75746d7d8c3c386eb12e4a853f97bc821c577f2635aba078777ed3466c5dfd2f"),
        Part("decoder.int8.onnx", 11_845_274, "0222a86147299d4dee90edf95b6d13827edb42ad8b7c9cf0b2582f030937c0b5"),
        Part("joiner.int8.onnx", 6_355_277, "cbd02f3696e9944970111fb439d9c3fd365a80374565f13f2b9c7007d253fc98"),
        Part("tokens.txt", 93_939, "d58544679ea4bc6ac563d1f545eb7d474bd6cfa467f0a6e2c1dc1c7d37e3c35d"),
    )

    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object WaitingForNetwork : State
        data object Verifying : State
        data object Failed : State
        data object Ready : State
    }

    private val main = Handler(Looper.getMainLooper())
    private var verifying = false
    private var failed = false

    fun file(context: Context, name: String) = File(directory(context), name)

    private fun partial(context: Context, name: String) = file(context, "$name.part")

    private fun directory(context: Context) =
        File(checkNotNull(context.getExternalFilesDir(null)) { "Kein Speicher" }, "parakeet-v3")

    fun isReady(context: Context) = parts.all { file(context, it.name).length() == it.size }

    /** Startet, was noch fehlt. Bereits geprüfte Dateien werden nicht erneut geladen. */
    fun download(context: Context) {
        failed = false
        val manager = context.getSystemService(DownloadManager::class.java)
        directory(context).mkdirs()
        val edit = prefs(context).edit()
        for (part in parts) {
            if (file(context, part.name).length() == part.size) continue
            prefs(context).getLong(part.name, -1).takeIf { it >= 0 }?.let { manager.remove(it) }
            partial(context, part.name).delete()
            val request = DownloadManager.Request(Uri.parse(BASE_URL + part.name))
                .setTitle("Murmel: ${part.name}")
                .setAllowedOverMetered(false)
                .setAllowedOverRoaming(false)
                .setDestinationUri(Uri.fromFile(partial(context, part.name)))
            edit.putLong(part.name, manager.enqueue(request))
        }
        edit.apply()
    }

    /**
     * Aktueller Stand, auf dem Hauptthread abzufragen. Stößt nebenbei die Prüfung
     * an, sobald alles geladen ist, auch wenn Murmel zwischendurch beendet war.
     */
    fun poll(context: Context): State {
        if (isReady(context)) return State.Ready
        if (verifying) return State.Verifying
        if (failed) return State.Failed

        val missing = parts.filter { file(context, it.name).length() != it.size }
        val ids = missing.map { prefs(context).getLong(it.name, -1) }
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
            verify(context.applicationContext, missing)
            return State.Verifying
        }
        if (waiting) return State.WaitingForNetwork
        return State.Downloading(bytes.toFloat() / missing.sumOf { it.size })
    }

    private fun verify(context: Context, missing: List<Part>) {
        verifying = true
        thread(name = "murmel-verify") {
            val ok = runCatching {
                missing.all { part ->
                    val partial = partial(context, part.name)
                    sha256(partial) == part.sha256 && partial.renameTo(file(context, part.name))
                }
            }.onFailure { Log.e("Murmel", "Prüfung fehlgeschlagen", it) }.getOrDefault(false)
            main.post {
                verifying = false
                failed = !ok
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

    private fun prefs(context: Context) =
        context.getSharedPreferences("downloads", Context.MODE_PRIVATE)
}
