package com.nexora.ai

/**
 * Baut aus einer kurzen Spielidee einen sehr ausführlichen Game-Prompt,
 * den man in NEXORA oder einer großen KI zum Programmieren eines Spiels nutzen kann.
 */
object PromptForge {

    private class Genre(val name: String, val match: Regex, val core: List<String>, val content: List<String>)

    private val GENRES = listOf(
        Genre(
            "Idle-/Clicker-Game",
            Regex("idle|idel|clicker|klicker|klick|incremental|afk|cookie"),
            listOf(
                "Kern-Loop: Tippen bringt Währung, Währung kauft Generatoren, Generatoren produzieren automatisch weiter.",
                "Mindestens 12 Generatoren mit exponentiell steigenden Kosten (Kosten = Basis × 1,15^Anzahl) und eigener Animation.",
                "Upgrades, die einzelne Generatoren x2, x3 oder x5 verstärken, und globale Multiplikatoren.",
                "Prestige-System: Neustart gegen eine Prestige-Währung, die dauerhaft alles beschleunigt; eigener Prestige-Shop mit mindestens 8 Vorteilen.",
                "Offline-Einnahmen: Beim Öffnen wird berechnet, was in der Abwesenheit verdient wurde (maximal 8 Stunden), mit schönem Willkommen-zurück-Fenster.",
                "Große Zahlen sauber formatieren (1,5 Tsd., 2,3 Mio., 4,1 Mrd., danach aa, ab, ac …).",
                "Zufällige goldene Bonus-Objekte, die kurz erscheinen und angetippt werden müssen.",
                "Erfolge (mindestens 25) mit kleinen Belohnungen und eigener Erfolge-Seite.",
                "Statistik-Seite: gesamt verdient, Klicks, Spielzeit, Prestige-Anzahl."
            ),
            listOf("12+ Generatoren, 40+ Upgrades, 25+ Erfolge, Prestige mit 8+ Vorteilen")
        ),
        Genre(
            "Tycoon-/Wirtschaftsspiel",
            Regex("tycoon|tykoon|taikun|firma|business|imperium|fabrik|manager|unternehmen|freizeitpark|restaurant|hotel|shop|wirtschaft"),
            listOf(
                "Spieler baut ein Unternehmen auf: Gebäude/Stationen platzieren, aufwerten, verbessern.",
                "Wirtschaftssystem: Einnahmen, Ausgaben, Gehälter, Strom, Miete, Kredite mit Zinsen, Gewinn pro Tag.",
                "Kunden als kleine Figuren mit eigener KI: Bedürfnisse (Hunger, Spaß, Geduld), Wege, Zufriedenheit und Bewertungen.",
                "Personal einstellen und entlassen: Fähigkeiten, Gehalt, Müdigkeit, Beförderungen.",
                "Preise selbst festlegen; Nachfrage reagiert realistisch darauf.",
                "Forschungsbaum mit mindestens 20 Techniken, die neue Gebäude, Produkte und Boni freischalten.",
                "Konkurrenz-Bots, die ebenfalls wachsen, Preise senken und Kunden abwerben; ihre Stärke hängt von der Schwierigkeit ab.",
                "Zufallsereignisse: Inspektion, Hitzewelle, Stromausfall, Influencer-Besuch, Börsencrash.",
                "Finanz-Diagramme der letzten 30 Tage, Ziele und Meilensteine (erste Million, 100 Mitarbeiter …).",
                "Zeitsteuerung: Pause, 1x, 2x, 4x."
            ),
            listOf("15+ Gebäude/Produkte, 20+ Forschungen, 10+ Ereignisse, 3 Konkurrenten, 30 Meilensteine")
        ),
        Genre(
            "Shooter",
            Regex("shooter|schütz|schiess|schieß|ballern|fps|waffe|zombie|sniper|battle ?royale|krieg|soldat|alien"),
            listOf(
                "Ansicht: Top-Down oder Seitenansicht (je nach Idee), flüssige Bewegung mit Beschleunigung und Trägheit.",
                "Steuerung Handy: virtueller Joystick links zum Laufen, rechter Joystick zum Zielen und Schießen; PC: WASD + Maus.",
                "Mindestens 6 Waffen (Pistole, MP, Schrotflinte, Sniper, Raketenwerfer, Laser) mit Schaden, Feuerrate, Streuung, Magazin und Nachladezeit.",
                "Mindestens 6 Gegnertypen (Läufer, Panzer, Schütze, Explodierer, Flieger, Boss) mit eigenem Verhalten.",
                "Gegner-KI: Spieler suchen, Deckung nutzen, ausweichen, auf schweren Stufen umzingeln und vorhersagend zielen.",
                "Wellen-System mit steigender Stärke und einem Bosskampf alle 5 Wellen (Boss mit mehreren Angriffsphasen).",
                "Zwischen den Wellen ein Shop: Waffen, Upgrades, Rüstung, Medipacks mit verdienten Münzen.",
                "Power-ups: Schild, doppelter Schaden, Tempo, Heilung.",
                "Trefferfeedback: Mündungsfeuer, Patronenhülsen, Blutspritzer oder Funken, Schadenszahlen, Kamerawackeln."
            ),
            listOf("25+ Wellen, 6+ Waffen, 6+ Gegnertypen, 5 Bosse, 15+ Upgrades")
        ),
        Genre(
            "Simulator",
            Regex("simulat|farm|bauernhof|landwirt|bus|lkw|truck|zug|flug|pilot|angel|koch|haustier|stadt|city"),
            listOf(
                "Realistische Systeme, die ineinandergreifen (z. B. Wetter, Jahreszeiten, Tageszeit, Verschleiß, Energie).",
                "Tag-Nacht-Zyklus mit Licht- und Farbwechsel, Kalender mit Wochentagen und Jahreszeiten.",
                "Aufgaben/Aufträge mit Belohnungen, die immer anspruchsvoller werden.",
                "Wirtschaft: Geld verdienen, Ausrüstung kaufen, verbessern und reparieren.",
                "Fahrzeuge oder Werkzeuge mit glaubhafter Physik (Beschleunigung, Bremsweg, Gewicht).",
                "Bots/NPCs, die eigenständig arbeiten oder Konkurrenz machen; ihr Können hängt von der Schwierigkeit ab.",
                "Freischaltbare Gebiete und Inhalte durch Fortschritt.",
                "Minikarte und Übersicht über alle laufenden Prozesse."
            ),
            listOf("5+ Gebiete, 20+ Aufträge, 15+ Gegenstände/Fahrzeuge, Jahreszeiten")
        ),
        Genre(
            "Rennspiel",
            Regex("renn|racing|race|\\bauto|kart|drift|motorrad|formel"),
            listOf(
                "Mehrere Strecken mit Kurven, Sprüngen, Abkürzungen und Hindernissen.",
                "Fahrphysik mit Beschleunigung, Drift, Nitro und Kollisionen.",
                "KI-Fahrer, die Ideallinie fahren, überholen und Fehler machen; Stärke je Schwierigkeit.",
                "Garage: Autos kaufen, lackieren und tunen (Motor, Reifen, Nitro).",
                "Modi: Einzelrennen, Meisterschaft, Zeitfahren mit Geisterauto."
            ),
            listOf("6+ Strecken, 8+ Autos, Meisterschaft mit Punktetabelle")
        ),
        Genre(
            "Tower Defense / Strategie",
            Regex("tower|defense|defence|strategie|rts|armee|burg|festung|verteidig"),
            listOf(
                "Karten mit Wegen, auf denen Gegnerwellen laufen; Türme an freien Plätzen bauen.",
                "Mindestens 8 Turmtypen mit je 3 Ausbaustufen und Spezialisierung.",
                "Gegnertypen mit Resistenzen (gepanzert, schnell, fliegend, heilend, Boss).",
                "Wirtschaft: Gold pro Treffer und Welle, Türme verkaufen.",
                "Gegner-Kommandant-Bot, der Wellen an deine Verteidigung anpasst (schwere Stufen)."
            ),
            listOf("5+ Karten, 30+ Wellen, 8+ Türme, 8+ Gegnertypen")
        ),
        Genre(
            "Jump-'n'-Run / Plattformer",
            Regex("jump|platform|plattform|hüpf|mario|parkour|runner"),
            listOf(
                "Präzise Steuerung: Laufen, Springen mit variabler Höhe, Coyote-Time, Doppelsprung, Wandsprung.",
                "Level mit Plattformen, Fallen, beweglichen Elementen, Geheimgängen und Sammelobjekten.",
                "Gegner mit Mustern und ein Boss am Ende jeder Welt.",
                "Checkpoints, Sterne-Bewertung pro Level und Levelauswahl-Karte."
            ),
            listOf("3 Welten mit je 5 Levels, 3 Bosse, versteckte Sammelobjekte")
        ),
        Genre(
            "Rollenspiel / Abenteuer",
            Regex("rpg|rollenspiel|abenteuer|quest|dungeon|open ?world|held|magie|fantasy"),
            listOf(
                "Charakter mit Werten (Leben, Mana, Stärke, Geschick), Level-Aufstieg und Talentbaum.",
                "Inventar, Ausrüstung mit Seltenheitsstufen, Händler und Crafting.",
                "Quests mit Dialogen und Entscheidungen, Haupt- und Nebenquests.",
                "Kampfsystem (Echtzeit oder rundenbasiert) mit Fähigkeiten und Abklingzeiten.",
                "Gegner-KI mit Rollen (Nahkampf, Fernkampf, Heiler) und Bossen."
            ),
            listOf("3+ Gebiete, 15+ Quests, 40+ Gegenstände, 10+ Fähigkeiten")
        ),
        Genre(
            "Horror-Spiel",
            Regex("horror|grusel|angst|geister|monster"),
            listOf(
                "Dunkle Umgebung mit Taschenlampe (Lichtkegel per Canvas), begrenzte Batterie.",
                "Monster-KI, die Geräusche hört, sucht, jagt und sich zurückzieht; Schwierigkeit bestimmt Tempo und Gehör.",
                "Verstecken, Rätsel lösen, Schlüssel finden, Notizen mit Geschichte.",
                "Gruselige Soundkulisse und Jump-Scares mit Bedacht."
            ),
            listOf("5+ Räume/Abschnitte, 8+ Rätsel, 2 Enden")
        ),
        Genre(
            "Sportspiel",
            Regex("fußball|fussball|basketball|tennis|golf|sport|hockey|bowling"),
            listOf(
                "Echte Spielregeln der Sportart, Ballphysik und Spielerbewegung.",
                "Gegner-Bots mit Taktik; Schwierigkeit bestimmt Tempo, Präzision und Taktik.",
                "Turnier-Modus, Teamauswahl, Statistiken und Wiederholung von Toren/Punkten."
            ),
            listOf("Turnier mit 8 Teams, Ligatabelle, Statistiken")
        ),
        Genre(
            "Puzzle-/Denkspiel",
            Regex("puzzle|rätsel|raetsel|logik|match|sudoku|denk"),
            listOf(
                "Klare Regeln, die im Spiel schrittweise erklärt werden (Tutorial-Level).",
                "Handgebaute oder generierte Level mit steigender Schwierigkeit.",
                "Hinweise, Rückgängig-Knopf, Sterne-Bewertung und Zeit- oder Zugrekord."
            ),
            listOf("50+ Level, 5 Spielmechaniken, die nacheinander eingeführt werden")
        )
    )

    private val DEFAULT = Genre(
        "eigenes Spiel",
        Regex("(?!)"),
        listOf(
            "Entwickle aus der Idee eine eigene, überraschende Kernmechanik und erkläre sie kurz im Spiel.",
            "Klarer Spielablauf: Ziel, Herausforderung, Belohnung, Steigerung.",
            "Gegner oder Bots mit eigener KI, die sich an die gewählte Schwierigkeit anpasst.",
            "Fortschritt durch Upgrades, Freischaltungen oder neue Level."
        ),
        listOf("mindestens 10 Level oder 20 Minuten abwechslungsreiche Spielzeit")
    )

    fun detect(idea: String): String {
        val t = idea.lowercase()
        return (GENRES.firstOrNull { it.match.containsMatchIn(t) } ?: DEFAULT).name
    }

    fun build(ideaRaw: String): String {
        val idea = ideaRaw.trim()
        val t = idea.lowercase()
        val g = GENRES.firstOrNull { it.match.containsMatchIn(t) } ?: DEFAULT
        val sb = StringBuilder()
        fun h(title: String) { sb.append("\n## ").append(title).append("\n") }
        fun b(line: String) { sb.append("- ").append(line).append("\n") }

        sb.append("# Auftrag\n")
        sb.append("Du bist ein erfahrener Game-Designer und Web-Spieleentwickler. Programmiere ein komplettes, ")
        sb.append("sofort spielbares, wunderschön gestaltetes ").append(g.name).append(" als EINE einzige HTML-Datei ")
        sb.append("(HTML, CSS und JavaScript in einer Datei). Keine externen Bibliotheken, keine Bilder oder Sounds aus dem Internet: ")
        sb.append("alle Grafiken mit Canvas, SVG oder CSS zeichnen, alle Töne mit der Web Audio API erzeugen.\n")

        h("Spielidee")
        sb.append(idea).append("\n")
        sb.append("Gib dem Spiel einen coolen, passenden Namen und eine kurze Hintergrundgeschichte.\n")

        h("Genre-Kern: " + g.name)
        g.core.forEach { b(it) }

        h("Schwierigkeit und Bot-KI")
        b("Im Startmenü wählt man die Schwierigkeit: Leicht, Mittel, Schwer und Extrem.")
        b("Alle Werte stehen in einem CONFIG-Objekt pro Stufe: Reaktionszeit der Bots, Treffergenauigkeit, Tempo, Anzahl, Lebenspunkte, Aggressivität, Belohnungen.")
        b("Leicht: Bots reagieren langsam (ca. 900 ms), machen oft Fehler. Mittel: ca. 500 ms. Schwer: ca. 250 ms, nutzen Taktik. Extrem: ca. 120 ms, arbeiten zusammen und lernen aus dem Verhalten des Spielers.")
        b("Die gewählte Schwierigkeit wird angezeigt und gespeichert; sie lässt sich im Pause-Menü ändern.")

        h("Steuerung")
        b("Zuerst fürs Handy (Hochformat) gebaut, funktioniert auch am PC.")
        b("Große Touch-Knöpfe bzw. virtuelle Joysticks, Wischgesten wo sinnvoll; Tastatur und Maus am PC.")
        b("Vollbild ohne Scrollen und Zoomen; Canvas scharf mit devicePixelRatio; passt sich jeder Bildschirmgröße an.")

        h("Menüs und Oberfläche")
        b("Titelbildschirm mit animiertem Hintergrund, großem Logo-Schriftzug und den Knöpfen Spielen, Fortsetzen, Schwierigkeit, Einstellungen, Anleitung.")
        b("Übersichtliches HUD (Leben, Punkte, Geld, Welle/Level, Minikarte falls sinnvoll).")
        b("Pause-Menü, Game-Over- und Sieg-Bildschirm mit Statistik und Neustart.")
        b("Einstellungen: Ton, Musik, Vibration (navigator.vibrate), Grafikqualität.")
        b("Kurzes interaktives Tutorial beim ersten Start.")

        h("Grafik und Effekte")
        b("Einheitlicher, moderner Stil passend zur Idee (z. B. Neon, Low-Poly-Look, Pixel-Art oder Comic) mit abgestimmter Farbpalette.")
        b("Partikeleffekte, Lichtschein (Glow), Kamerawackeln, Trefferblitze, Schatten, weiche Übergänge zwischen Bildschirmen.")
        b("Flüssige 60 FPS mit requestAnimationFrame und deltaTime; Objekt-Pooling für Kugeln und Partikel.")

        h("Sound")
        b("Soundeffekte (Treffer, Klick, Kauf, Level-Aufstieg) und eine kurze, loopende Hintergrundmelodie, alles per Web Audio API synthetisiert.")
        b("Ton startet erst nach dem ersten Antippen (Browser-Regel).")

        h("Speichern und Fortschritt")
        b("Speichern in localStorage: Spielstand, Highscores, Geld, Freischaltungen, Einstellungen, Schwierigkeit.")
        b("Automatisch alle 10 Sekunden und beim Verlassen (visibilitychange); Knopf Fortsetzen im Menü.")
        b("Erfolge und Bestenliste (Top 10 lokal).")

        h("Umfang")
        g.content.forEach { b(it) }
        b("Kein Platzhalter-Inhalt: alles muss wirklich spielbar sein.")

        h("Technik")
        b("Saubere Struktur: CONFIG, State, Input, Update, Render, UI, Audio, Save, jeweils mit Kommentaren.")
        b("Keine Fehler in der Konsole, kein Absturz bei schnellem Tippen oder Größenänderung des Fensters.")

        h("Qualitäts-Checkliste vor der Ausgabe")
        b("Alle Knöpfe funktionieren, jede Schwierigkeit fühlt sich spürbar anders an.")
        b("Speichern und Laden getestet, Spiel ist auf dem Handy bedienbar.")
        b("Das Spiel macht in den ersten 30 Sekunden Spaß.")

        h("Ausgabe")
        sb.append("Gib den kompletten Code in einem einzigen ```html Codeblock aus, vollständig und ohne Auslassungen ")
        sb.append("wie „hier restlichen Code einfügen“. Danach eine kurze Spielanleitung auf Deutsch.\n")
        return sb.toString()
    }
}
