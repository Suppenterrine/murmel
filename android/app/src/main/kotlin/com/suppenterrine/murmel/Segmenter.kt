package com.suppenterrine.murmel

const val SAMPLE_RATE = 16_000

/**
 * Zerlegt eine laufende Aufnahme in Abschnitte, die schon während des Sprechens
 * umgewandelt werden können. Dadurch bleibt am Ende nur das letzte Stück übrig,
 * und der Speicherbedarf des Modells wächst nicht mit der Diktatlänge.
 *
 * Geschnitten wird an der leisesten Stelle zwischen [MIN] und [MAX], also
 * möglichst in einer Sprechpause und nicht mitten im Wort.
 */
class Segmenter {
    private var buffer = FloatArray(MAX)
    private var size = 0

    /** Nimmt Samples auf und gibt fertige Abschnitte zurück. */
    fun add(samples: FloatArray): List<FloatArray> {
        val done = mutableListOf<FloatArray>()
        var offset = 0
        while (offset < samples.size) {
            val n = minOf(samples.size - offset, MAX - size)
            samples.copyInto(buffer, size, offset, offset + n)
            size += n
            offset += n
            if (size == MAX) {
                val cut = quietestPoint()
                done += buffer.copyOf(cut)
                buffer.copyInto(buffer, 0, cut, size)
                size -= cut
            }
        }
        return done
    }

    /** Der Rest nach dem letzten Schnitt. */
    fun flush(): FloatArray = buffer.copyOf(size).also { size = 0 }

    private fun quietestPoint(): Int {
        var best = MAX
        var bestEnergy = Double.MAX_VALUE
        var start = MIN
        while (start + WINDOW <= MAX) {
            var energy = 0.0
            for (i in start until start + WINDOW) energy += buffer[i] * buffer[i]
            if (energy < bestEnergy) {
                bestEnergy = energy
                best = start + WINDOW / 2
            }
            start += WINDOW / 4
        }
        return best
    }

    companion object {
        const val MIN = 10 * SAMPLE_RATE
        const val MAX = 20 * SAMPLE_RATE
        private const val WINDOW = SAMPLE_RATE / 5
    }
}
