# Murmel für Android

Ein schwebender Knopf, der in jedem Textfeld erscheint: tippen, sprechen, tippen,
der Text steht im Feld. Die gewohnte Tastatur bleibt offen. Alternativ gibt es
Murmel als eigene Mikrofon-Tastatur (in den Android-Einstellungen aktivieren).

Der Knopf ist ein Bedienungshilfe-Dienst, denn nur der darf über fremden Apps in
Textfelder schreiben. Er kann den Bildschirm nicht lesen
(`canRetrieveWindowContent="false"`) und erfährt nur, welches Feld aktiv ist und
was am Cursor steht. Ist Androids „Erweiterter Schutz“ eingeschaltet, kann das
System solche Dienste sperren.

Die Erkennung läuft vollständig auf dem Gerät. Internet wird nur für den Modell-Download
gebraucht.

Eigenständiger Client, keine Portierung der Desktop-App (Northstar §10).
Voraussetzungen: Android 13, arm64, rund 1 GB freier Speicher.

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

Die Fassung für den Play Store baut GitHub: [`PLAY-STORE.md`](PLAY-STORE.md).

## Prüfen

```powershell
.\gradlew testDebugUnitTest lintRelease
```

Die Gerätetests laufen gegen die Debug-Fassung (`assembleDebug assembleDebugAndroidTest`, beide
installieren): Aus der Release-Fassung entfernt R8, was die Tests brauchen.

Sie bedienen Knopf und Tastatur und spielen statt des Mikrofons eine
Aufnahme ein. Vorher in der App mindestens ein Modell laden und die
Aufnahme „Alles hat ein Ende, nur die Wurst hat zwei“ ablegen, umgerechnet aus
`test_wavs/de.wav` im Hugging-Face-Repo des Parakeet-Modells:

```powershell
ffmpeg -i de.wav -ar 16000 -ac 1 -c:a pcm_s16le -bitexact -map_metadata -1 test.wav
adb push test.wav /sdcard/Android/data/com.suppenterrine.murmel/files/test.wav
adb shell am instrument -w com.suppenterrine.murmel.test/androidx.test.runner.AndroidJUnitRunner
```

Danach ist der Knopf ausgeschaltet und muss neu aktiviert werden: Android beendet
die App nach dem Test, und das schaltet Bedienungshilfen ab.

`gradlew connectedAndroidTest` eignet sich dafür nicht: Es deinstalliert die App
danach und nimmt das Modell mit.

## Modelle

| Modell            |    Größe | Wofür                                 |
| ----------------- | -------: | ------------------------------------- |
| Parakeet V3       |   671 MB | Standard: schnell, genau, 25 Sprachen |
| Nemotron 3.5      |   682 MB | schreibt live mit, auch Deutsch       |
| Canary 180M Flash |   207 MB | wenig Speicher; de, en, es, fr        |
| Whisper Turbo     | 1.036 MB | 99 Sprachen, deutlich langsamer       |

## Aufbau

| Datei                                    | Aufgabe                                                        |
| ---------------------------------------- | -------------------------------------------------------------- |
| `FloatingButton.kt`                      | Schwebender Knopf, Einfügen in fremde Apps                     |
| `MarbleDrawable.kt`                      | Die Murmel mit beweglichem Band                                |
| `SpeechModel.kt`                         | Die wählbaren Modelle mit Quellen und Prüfsummen               |
| `Settings.kt`                            | Alle Einstellungen                                             |
| `MainActivity.kt`, `Ui.kt`, `*Screen.kt` | App mit Startseite, Modellen, Einstellungen (Compose)          |
| `MurmelIme.kt`                           | Tastatur, Zustände, Einfügen ins Textfeld                      |
| `Dictation.kt`                           | Ein Diktat von der Aufnahme bis zum Text                       |
| `Segmenter.kt`                           | Schneidet lange Diktate in Sprechpausen                        |
| `SpeechEngine.kt`                        | Lädt das gewählte Modell und rechnet; Live oder in Abschnitten |
| `ModelStore.kt`                          | Modell-Download mit Prüfsummen                                 |
