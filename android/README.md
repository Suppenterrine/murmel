# Murmel für Android

Eine Mikrofon-Tastatur: tippen, sprechen, tippen, der Text steht im Feld. Die
Erkennung läuft vollständig auf dem Gerät. Internet wird nur für den einmaligen
Modell-Download gebraucht.

Eigenständiger Client, keine Portierung der Desktop-App (Northstar §10).
Voraussetzungen: Android 11, arm64, rund 1 GB freier Speicher.

## Bauen und installieren

Braucht das Android SDK und ein JDK ab 17, etwa das aus Android Studio:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
cd android
.\gradlew assembleRelease
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r app\build\outputs\apk\release\app-release.apk
```

Signiert wird mit dem lokalen Debug-Schlüssel (`~/.android/debug.keystore`).
Updates über eine bestehende Installation gehen nur mit demselben Schlüssel.

Die Version kommt aus `src-tauri/Cargo.toml`.

## Prüfen

```powershell
.\gradlew testDebugUnitTest lintRelease
```

Der Gerätetest bedient die echte Tastatur und spielt statt des Mikrofons eine
Aufnahme ein. Vorher in der App das Modell laden und eine deutsche Aufnahme
(16 kHz, mono, WAV mit 44-Byte-Kopf) ablegen:

```powershell
adb push de.wav /sdcard/Android/data/com.suppenterrine.murmel/files/test.wav
adb shell am instrument -w com.suppenterrine.murmel.test/androidx.test.runner.AndroidJUnitRunner
```

`gradlew connectedAndroidTest` eignet sich dafür nicht: Es deinstalliert die App
danach und nimmt das Modell mit.

## Aufbau

| Datei              | Aufgabe                                                 |
| ------------------ | ------------------------------------------------------- |
| `MurmelIme.kt`     | Tastatur, Zustände, Einfügen ins Textfeld               |
| `Dictation.kt`     | Ein Diktat von der Aufnahme bis zum Text                |
| `Segmenter.kt`     | Schneidet lange Diktate in Sprechpausen                 |
| `SpeechEngine.kt`  | Parakeet V3 über sherpa-onnx, entlädt nach fünf Minuten |
| `ModelStore.kt`    | Modell-Download mit Prüfsummen                          |
| `SetupActivity.kt` | Einrichtung und Testfeld                                |
