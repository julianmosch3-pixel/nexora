# NEXORA

Deine eigene KI-App für Android. NEXORA läuft **komplett offline auf dem Handy**, ohne Server, Konto oder Kosten.

## Download

**[NEXORA.apk herunterladen](https://github.com/julianmosch3-pixel/nexora/releases/latest/download/NEXORA.apk)**

1. Link auf dem Android-Handy öffnen. Die APK wird heruntergeladen.
2. Datei öffnen und „Installation aus unbekannten Quellen“ erlauben.
3. NEXORA starten und einmalig das KI-Gehirn laden (ca. 1,6 GB, am besten im WLAN).
4. Fertig. Ab dann funktioniert NEXORA auch ohne Internet.

## Was NEXORA kann

- **Chat**: Fragen aller Art
- **Bild**: zeichnet Bilder (als Vektorgrafik)
- **Spiel** und **App**: baut kleine HTML-Spiele und -Apps, die direkt in NEXORA starten
- **Tabelle**: übersichtliche Tabellen
- **Animation**: kleine animierte Filme
- **Lernen**: Erklärungen mit Quiz
- **Game Prompts**: riesige Bauplan-Prompts für Shooter, Simulatoren, Tycoons, Idle Games und eigene Spielideen
- **Bot-Schwierigkeit**: jedes gebaute Spiel hat Leicht, Mittel und Schwer
- **Meine Spiele**: Gebautes speichern, fertigen Code einfügen, jederzeit wieder spielen und als Symbol auf den Startbildschirm legen

## Voraussetzungen

- Android 8 oder neuer, 64-Bit-Handy
- Mindestens ca. 4 GB Arbeitsspeicher (RAM), besser 6 GB oder mehr
- Ca. 2 GB freier Speicher

## Technik

- KI-Modell: [Qwen 2.5 1.5B Instruct](https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct), Lizenz Apache 2.0
- Läuft mit Google MediaPipe LLM Inference direkt auf dem Gerät
- Jeder Push auf `main` baut automatisch eine neue APK (GitHub Actions) und veröffentlicht sie unter „Releases“

## Hinweis zum Signaturschlüssel

`app/nexora.jks` signiert die App, damit Updates sich über die alte Version installieren lassen. Für ein Hobby-Projekt unter Freunden ist das okay. Für eine öffentliche App solltest du den Schlüssel als GitHub-Secret speichern statt im Repository.
