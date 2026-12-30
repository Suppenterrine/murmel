package com.suppenterrine.murmel

/**
 * Ein ladbares Sprachmodell. Die Genauigkeit (0 bis 100) stammt aus dem
 * Katalog der Desktop-App (src-tauri/src/catalog/catalog.json). Das Tempo ist
 * eigene Einschätzung nach Messungen auf einem Galaxy S24 Ultra.
 */
class SpeechModel(
    val id: String,
    val name: String,
    val description: Int,
    val languageCount: Int,
    val speed: Int,
    val accuracy: Int,
    val license: String,
    /** Kann schon während des Sprechens Text liefern. */
    val live: Boolean,
    val kind: Kind,
    /** Auf einen Commit festgenagelt, damit die Prüfsummen dauerhaft passen. */
    val baseUrl: String,
    val parts: List<Part>,
    /** Leer: Das Modell erkennt die Sprache selbst und lässt sich nicht festlegen. */
    val languages: Set<String> = emptySet(),
) {
    enum class Kind { PARAKEET, NEMOTRON, CANARY, WHISPER }

    class Part(val name: String, val size: Long, val sha256: String)

    val bytes = parts.sumOf { it.size }

    companion object {
        private const val HUGGING_FACE = "https://huggingface.co"

        val all = listOf(
            SpeechModel(
                id = "parakeet-v3",
                name = "Parakeet V3",
                description = R.string.model_parakeet,
                languageCount = 25,
                speed = 90,
                accuracy = 88,
                license = "CC BY 4.0",
                live = false,
                kind = Kind.PARAKEET,
                baseUrl = "$HUGGING_FACE/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/" +
                    "resolve/1b9656b62082e659d631466eedad15e7fa75b2e0/",
                parts = listOf(
                    Part("encoder.int8.onnx", 653_312_901, "75746d7d8c3c386eb12e4a853f97bc821c577f2635aba078777ed3466c5dfd2f"),
                    Part("decoder.int8.onnx", 11_845_274, "0222a86147299d4dee90edf95b6d13827edb42ad8b7c9cf0b2582f030937c0b5"),
                    Part("joiner.int8.onnx", 6_355_277, "cbd02f3696e9944970111fb439d9c3fd365a80374565f13f2b9c7007d253fc98"),
                    Part("tokens.txt", 93_939, "d58544679ea4bc6ac563d1f545eb7d474bd6cfa467f0a6e2c1dc1c7d37e3c35d"),
                ),
            ),
            SpeechModel(
                id = "nemotron-3.5",
                name = "Nemotron 3.5",
                description = R.string.model_nemotron,
                languageCount = 28,
                speed = 70,
                accuracy = 82,
                license = "OpenMDW 1.1",
                live = true,
                kind = Kind.NEMOTRON,
                baseUrl = "$HUGGING_FACE/csukuangfj2/sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11/" +
                    "resolve/ab43d895f5985b1bbab8b6eac8607fcdc05343f3/",
                parts = listOf(
                    Part("encoder.int8.onnx", 657_601_403, "012e9321373af99021415e0b0eb3ec827b4be3153be6f30d9b448fe65e896e68"),
                    Part("decoder.int8.onnx", 14_978_075, "19f9c98fc6d0a2c33a65a43b36fdb2e914c26c0aa9764be3aebc502a1e982fb0"),
                    Part("joiner.int8.onnx", 9_504_438, "4101c7c679a0bc30483794b27a059e34e79232aa2068d78d51231a22c8b0d7ce"),
                    Part("tokens.txt", 131_440, "729cc103155bafa785f9cd45746cd41cabe97eab7182fc04d594129587958f8a"),
                ),
                languages = setOf("de", "en", "es", "fr", "it", "nl", "pl", "pt", "tr"),
            ),
            SpeechModel(
                id = "canary-180m",
                name = "Canary 180M Flash",
                description = R.string.model_canary,
                languageCount = 4,
                speed = 98,
                accuracy = 88,
                license = "CC BY 4.0",
                live = false,
                kind = Kind.CANARY,
                baseUrl = "$HUGGING_FACE/csukuangfj/sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8/" +
                    "resolve/9077164e0d3dd1d5353743e89ceaa1d3a770838c/",
                parts = listOf(
                    Part("encoder.int8.onnx", 132_678_643, "7a75b4e2a5857a6dcc0819503bbe3fad66943db4a3ccf21d3f27c633667d303f"),
                    Part("decoder.int8.onnx", 74_437_848, "e41a2ab9c0c2fe81a1e8ade5a45fb02a74bc4db7d1f91b89a54a25e2cf79cba2"),
                    Part("tokens.txt", 53_555, "2dae6fc7815f9640645e0c765522b278ee0cef49b482d91f6913e334628d3e77"),
                ),
                languages = setOf("de", "en", "es", "fr"),
            ),
            SpeechModel(
                id = "whisper-turbo",
                name = "Whisper Turbo",
                description = R.string.model_whisper,
                languageCount = 99,
                speed = 25,
                accuracy = 88,
                license = "MIT",
                live = false,
                kind = Kind.WHISPER,
                baseUrl = "$HUGGING_FACE/csukuangfj/sherpa-onnx-whisper-turbo/" +
                    "resolve/2ca6ff69fc878651b770880507669577ac41c2ff/",
                parts = listOf(
                    Part("turbo-encoder.int8.onnx", 674_716_297, "b02dcdf54f348741e93fe732b67d933c8dcb6735655f710640143081db38878b"),
                    Part("turbo-decoder.int8.onnx", 361_080_764, "20accd02388482eb3a46bd615631adfdc85e1eb2c7db9ea3f02a40ffe6b81547"),
                    Part("turbo-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
                ),
                languages = setOf("de", "en", "es", "fr", "it", "nl", "pl", "pt", "tr"),
            ),
        )

        val default = all.first()
    }
}
