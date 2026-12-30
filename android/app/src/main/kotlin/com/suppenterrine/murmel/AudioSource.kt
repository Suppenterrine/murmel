package com.suppenterrine.murmel

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

/** Liefert 16-kHz-Mono. Als Schnittstelle, damit Tests eine Datei einspielen können. */
interface AudioSource {
    fun start()

    /** Blockiert, bis Samples da sind. Ein Wert <= 0 bedeutet: Die Quelle ist weg. */
    fun read(into: ShortArray): Int

    fun close()

    companion object {
        var create: () -> AudioSource = ::MicSource
    }
}

class MicSource : AudioSource {
    @SuppressLint("MissingPermission") // MurmelIme prüft die Berechtigung vor dem Start.
    private val record = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        // Zwei Sekunden Puffer: Ein kurzer Hänger soll keine Silben kosten.
        maxOf(
            2 * 2 * SAMPLE_RATE,
            AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            ),
        ),
    )

    override fun start() {
        check(record.state == AudioRecord.STATE_INITIALIZED) { "AudioRecord nicht initialisiert" }
        record.startRecording()
        check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Mikrofon belegt" }
    }

    override fun read(into: ShortArray): Int = record.read(into, 0, into.size)

    override fun close() = record.release()
}
