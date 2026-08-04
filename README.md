# epub-reader

Ein EPUB-Reader für Android mit Positionsgedächtnis, Lesezeichen und jederzeit erreichbarer
Kapitelübersicht.

## Funktionen

- **Bibliothek** — EPUBs über die System-Dateiauswahl importieren; Cover, Titel, Autor und
  Lesefortschritt auf einen Blick.
- **Positionsgedächtnis** — die zuletzt gelesene Stelle wird pro Buch gespeichert und beim nächsten
  Öffnen exakt wiederhergestellt, unabhängig von Schriftgröße und Lesemodus.
- **Lesezeichen** — beliebig viele Stellen pro Buch markieren, in einer Liste anspringen, löschen.
- **Kapitelübersicht** — Inhaltsverzeichnis jederzeit während des Lesens, aktuelles Kapitel
  hervorgehoben.
- **Volltextsuche** über das ganze Buch, mit Sprung zur Fundstelle.
- **Darstellung** — Scroll- oder Blättermodus, Schriftgröße, Zeilenabstand, Hell/Sepia/Dunkel.

## Technik

| Baustein | Wahl |
|---|---|
| EPUB-Parsing und Rendering | [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit) 3.3.0 |
| Oberfläche | Jetpack Compose (Material 3) |
| Persistenz | Room (Bücher, Lesezeichen), DataStore (Darstellung) |
| minSdk / targetSdk | 24 / 36 |

Readiums `Locator` ist der gemeinsame Nenner: Leseposition, Lesezeichen und Suchtreffer sind alle
derselbe Datentyp und werden als dessen JSON gespeichert.

Der Reader ist eine eigene `AppCompatActivity`, weil Readiums `EpubNavigatorFragment`
Fragment-basiert ist. Die Bedienelemente darüber sind Compose (`ComposeView`) und werden komplett
ausgeblendet, sobald sie nicht gebraucht werden — sonst würden sie die Gesten des Navigators
abfangen.

## Bauen

Der System-Standard ist auf diesem Rechner JDK 8; das Android Gradle Plugin 9 braucht mindestens
JDK 17. Deshalb bei jedem Gradle-Aufruf:

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk

./gradlew assembleDebug     # APK bauen
./gradlew testDebugUnitTest # Unit-Tests
./gradlew installDebug      # auf Gerät/Emulator installieren
```

`local.properties` muss auf das Android SDK zeigen (`sdk.dir=…`); die Datei ist bewusst nicht
eingecheckt.

## Automatisierung

| Workflow | Auslöser | Ergebnis |
|---|---|---|
| [`ci.yml`](.github/workflows/ci.yml) | Push und Pull Request auf `main`, manuell | Unit-Tests, Lint, Debug-APK — alles als Artefakt |
| [`release.yml`](.github/workflows/release.yml) | Montags 04:00 UTC, manuell | Release-APK als GitHub-Release |

Die Version eines Releases ist sein Datum: `versionName` = `2026.08.04`, `versionCode` =
`20260804`. Damit steigt der Code monoton, und Android erkennt jedes neue Wochen-APK als Update.
Lokale Builds tragen die Version `dev`; für einen datierten Build:

```bash
./gradlew assembleRelease -PappVersionName=2026.08.04 -PappVersionCode=20260804
```

### Signierung

Ohne hinterlegten Schlüssel baut der Release-Workflow ein **unsigniertes** APK — es lädt sich
herunter, lässt sich aber nicht installieren. Für installierbare Releases diese vier Repository-Secrets
anlegen:

| Secret | Inhalt |
|---|---|
| `KEYSTORE_BASE64` | Keystore, base64-kodiert: `base64 -w0 release.jks` |
| `KEYSTORE_PASSWORD` | Passwort des Keystores |
| `KEY_ALIAS` | Alias des Schlüssels |
| `KEY_PASSWORD` | Passwort des Schlüssels |

Einen Keystore erzeugt man einmalig mit:

```bash
keytool -genkeypair -v -keystore release.jks -keyalg RSA -keysize 2048 \
        -validity 10000 -alias epub-reader
```

Den Keystore sicher aufbewahren und **nicht** einchecken: Android akzeptiert Updates nur, wenn sie
mit demselben Schlüssel signiert sind.

## Nicht unterstützt

Kopiergeschützte Bücher (Readium LCP, Adobe ADEPT) werden beim Import mit einer Meldung abgelehnt —
die App bringt keine Entschlüsselung mit.
