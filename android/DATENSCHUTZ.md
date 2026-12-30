# Datenschutz: Murmel für Android

Stand: 30. Dezember 2026. Gilt für die Android-App „Murmel“.

**Kurz gesagt:** Deine Aufnahmen und Texte bleiben auf deinem Gerät. Wir betreiben
keinen Server dafür und erhalten diese Daten nicht.

## Mikrofon

Murmel nimmt nur auf, während du diktierst: vom ersten Antippen bis zum zweiten,
bis zum Abbrechen oder bis der Bildschirm ausgeht. Die Aufnahme liegt nur im
Arbeitsspeicher, wird auf dem Gerät in Text umgewandelt und danach verworfen.

## Bedienungshilfen (AccessibilityService API)

Der schwebende Knopf ist ein Dienst der Android-Bedienungshilfen. Murmel nutzt ihn,
um den Knopf über anderen Apps zu zeigen und dein Diktat ins aktive Textfeld zu
schreiben. Dafür erfährt Murmel, welches Textfeld in welcher App aktiv ist, und liest
den Text direkt am Cursor, um Leerzeichen richtig zu setzen und Live-Text zu
berichtigen. Den übrigen Bildschirm kann Murmel nicht lesen. Diese Angaben werden
weder dauerhaft gespeichert noch übertragen.

Du schaltest den Dienst selbst ein und kannst ihn in den Android-Einstellungen
jederzeit wieder ausschalten.

## Internet

Murmel benutzt das Internet nur, um ein Sprachmodell zu laden, wenn du das auslöst.
Die Dateien kommen von Hugging Face (huggingface.co). Dabei sieht der Anbieter wie
bei jedem Download technische Daten wie deine IP-Adresse; es gilt die
[Datenschutzerklärung von Hugging Face](https://huggingface.co/privacy).

## Was gespeichert wird

Auf dem Gerät liegen deine Einstellungen und die geladenen Modelle. Einen Verlauf
deiner Diktate gibt es nicht. Beim Deinstallieren wird alles entfernt.

Murmel enthält keine Werbung und keine Analysedienste. Absturzberichte erhalten wir
nur über Google Play, wenn du das in deinen Google-Einstellungen erlaubst.

## Kontakt

Verantwortlich ist der im Play Store genannte Entwickler. Fragen gerne dorthin oder als
[Issue auf GitHub](https://github.com/Suppenterrine/murmel/issues); Issues sind öffentlich.
