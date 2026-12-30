# Murmel im Play Store

**Stand 30.12.2026.** Die erste Fassung (1700002) ist von Hand hochgeladen. Der Ablauf folgt der
Anleitung von Hearth; die Menüs heißen je nach Ansicht etwas anders.

## Was bereitliegt

| Was                    | Wo                                                                 |
| ---------------------- | ------------------------------------------------------------------ |
| App für den Store      | AAB als Artefakt am GitHub-Lauf „Android“                          |
| Symbol, 512 × 512      | `store/bilder/symbol-512.png`                                      |
| Feature-Grafik         | `store/bilder/grafik-1024x500.png`                                 |
| Handy-Bilder           | `store/bilder/phone-1-….png` bis `phone-4-….png`                   |
| Tablet-Bilder, 7 Zoll  | `store/bilder/tablet7-1-….png` bis `tablet7-4-….png`               |
| Tablet-Bilder, 10 Zoll | `store/bilder/tablet10-1-….png` bis `tablet10-4-….png`             |
| Texte                  | `store/texte/`: `kurz.txt`, `lang.txt`, `neu.txt` (Release Notes)  |
| Datenschutzerklärung   | [`DATENSCHUTZ.md`](DATENSCHUTZ.md), als öffentliche GitHub-Adresse |
| Paketname              | `de.kernstand.murmel`, nach dem ersten Hochladen endgültig         |

Der **Upload-Schlüssel** liegt mit seinem Passwort nur auf dem Rechner des Owners und
in den GitHub-Secrets. Beides gehört in den Passworttresor.

## Zwei Fassungen auf einem Handy

Die Fassung vom Kabel heißt `com.suppenterrine.murmel`, die aus dem Store
`de.kernstand.murmel`. Sie liegen nebeneinander, mit eigenen Einstellungen und eigenen
Modellen. Eingeschaltet sein sollte nur ein schwebender Knopf, sonst erscheinen zwei.

## Bauen

**Actions → Android → Run workflow.** Den Knopf zeigt GitHub erst, wenn `android.yml`
auf `master` liegt. Ändert sich die Datei, läuft sie auch so einmal zur Probe.

| Secret                             | Inhalt                                           |
| ---------------------------------- | ------------------------------------------------ |
| `MURMEL_ANDROID_KEYSTORE_BASE64`   | der Upload-Schlüssel (Alias `murmel`) als Base64 |
| `MURMEL_ANDROID_KEYSTORE_PASSWORD` | sein Passwort                                    |
| `MURMEL_PLAY_SERVICE_ACCOUNT_JSON` | Schlüssel des Dienstkontos, nur für das Häkchen  |

Das Häkchen „In den Play Store (intern)“ ist voreingestellt. Dafür braucht es einmalig:

1. Play Console → **Users and permissions** → das Dienstkonto von Garn
   (`garn-upload@…`) → **App permissions → Add app → Murmel**, nur **Release apps to
   testing tracks** anhaken, speichern.
2. Seinen JSON-Schlüssel als Secret `MURMEL_PLAY_SERVICE_ACCOUNT_JSON` hinterlegen.

Vor jedem Lauf `store/texte/neu.txt` anpassen: Sie geht als Release Notes mit.

Die Versionsnummer für Google enthält die Nummer des Laufs. Eine neue Fassung zum
Testen braucht deshalb keine neue Murmel-Version.

### Symbole für Abstürze

Das veröffentlichte AAR von sherpa-onnx ist ohne Symbole. Der Lauf übersetzt die
Bibliothek deshalb selbst; Gradle legt die Symbole getrennt ins AAB, und Google nimmt
sie beim Hochladen mit. Für `libonnxruntime.so` gibt es keine: Sie kommt fertig und ohne
Symbole. Ein Absturz darin zeigt weiter nur Adressen.

R8 verkleinert die App; seine Zuordnung liegt ebenfalls im AAB. Was der native Teil über
den Namen sucht, schützt `app/proguard-rules.pro`.

Bei einer neuen sherpa-Fassung im Workflow `SHERPA_VERSION`, `SHERPA_COMMIT` und
`SHERPA_AAR_SHA256` ändern, dazu `build.gradle.kts` und `verification-metadata.xml`.

## Der interne Test

1. <https://play.google.com/console> → **Create app**: Name `Murmel`, Sprache Deutsch,
   **App**, **Free**.
2. **Test and release → Testing → Internal testing**, Reiter **Testers**: die
   Testerliste anhaken, **Save**.
3. **Create new release**, bei **Play App Signing** die Vorgabe annehmen.
4. Das AAB (aus der ZIP vom Lauf) hochladen, `neu.txt` als Release Notes eintragen.
5. **Next**, dann **Save and publish**.
6. Reiter **Testers** → **Copy link**, am Handy öffnen, annehmen, installieren.

Verlangt Google eine Datenschutzerklärung (**App content → Privacy policy**), die
GitHub-Adresse von `DATENSCHUTZ.md` eintragen.

## Der Store-Eintrag

**Grow users → Store presence → Main store listing**: Texte und Bilder von oben, die
Bilder in der Reihenfolge ihrer Nummern.

## Angaben unter „App content“

- **Bedienungshilfen (AccessibilityService API):** Kein Hilfsmittel für Menschen mit
  Behinderung im Sinne von Google (`isAccessibilityTool`), deshalb verlangt Google eine
  Erklärung und eine Zustimmung in der App. Der Dialog erscheint vor dem Einschalten.
  Zweck zum Eintragen: „Zeigt einen Diktierknopf, sobald ein Textfeld aktiv ist, und
  schreibt das auf dem Gerät erkannte Diktat in dieses Feld. Bildschirminhalte werden
  nicht gelesen.“ Google kann ein kurzes Video davon verlangen.
- **Datensicherheit:** Es werden keine Daten erhoben oder geteilt. Verarbeitung nur auf
  dem Gerät zählt bei Google nicht als Erheben.
- **Werbung:** nein.

Vor einer Veröffentlichung für alle kann Google bei privaten Konten einen geschlossenen
Test mit mehreren Testern über 14 Tage verlangen. Ob das hier gilt, zeigt die Console.

## Bilder neu machen

Der Bildermacher bedient die echte App. Das Handy ist entsperrt, Nemotron ist geladen
und `test.wav` liegt bereit ([README](README.md#prüfen)). Je Gerät einmal, für die
Tablets mit vorübergehend geänderter Bildschirmgröße:

```sh
adb shell wm size 1200x1920 && adb shell wm density 320    # 7 Zoll
adb shell am instrument -w -e class com.suppenterrine.murmel.StoreScreens -e store tablet7 \
  com.suppenterrine.murmel.test/androidx.test.runner.AndroidJUnitRunner
adb shell wm size reset && adb shell wm density reset
```

`phone` läuft ohne Änderung, `tablet10` mit `1920x1200` und `320`. Danach den Ordner
`Android/data/com.suppenterrine.murmel/files/store` holen und zusammensetzen:

```sh
node android/store/bilder.mjs <Ordner>
```
