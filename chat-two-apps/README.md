# DDA Support & DDA Ask Help (Android)

Twee gekoppelde Android-apps voor directe supportcommunicatie binnen het Digital Dope Advisors-ecosysteem.

- **`appA` / DDA Support** (`com.example.chata`) — app voor de gebruiker/klant om hulp te vragen.
- **`appB` / DDA Ask Help** (`com.example.chatb`) — app voor het DDA-team om vragen te ontvangen en te beantwoorden.

## Functie
- Bidirectionele berichten tussen de twee apps op hetzelfde apparaat (expliciete broadcasts).
- Berichtstatus (afgeleverd / ontvangen / peer niet geïnstalleerd).
- Snelle antwoordsuggesties (chips).
- Licht en donker thema (volgt systeem).
- Lege staat, scrollbare gespreksweergave, duidelijke afzender/tijd-labels.

## Bouwen
Vereist: Android SDK (platform 35, build-tools 35.0.1) + JDK 17.

De meegeleverde `gradlew`/wrapper in deze map is defect (wrapper-jar zonder manifest). Build met de systeem-toolchain:

```bash
# vanuit chat-two-apps/
# appA
SDK=/usr/lib/android-sdk; BT=$SDK/build-tools/35.0.1; PLATFORM=$SDK/platforms/android-35/android.jar
# (of gebruik het handmatige buildscript in /tmp/opencode/build_android.sh dat tijdens de redesign-run is gebruikt)
```

Alternatief: herstel de Gradle wrapper (`gradle wrapper --gradle-version 8.6`) en bouw met:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
./gradlew :appA:assembleDebug :appB:assembleDebug
```

## Installeren / testen
```bash
adb install -r appA/build/outputs/apk/debug/appA-debug.apk
adb install -r appB/build/outputs/apk/debug/appB-debug.apk
adb shell am start -n com.example.chata/.MainActivity
adb shell am start -n com.example.chatb/.MainActivity
```

## Technische notities
- Package-namen behouden (`com.example.chata` / `com.example.chatb`) voor compatibiliteit met bestaande installaties/broadcast-contract.
- `minSdk 24`, `targetSdk 34`, `compileSdk 35`.
- Geen onnodige dependencies; UI is native Android Views (geen extra libraries naast de platform SDK).
- Berichten worden lokaal in het proces gehouden (geen persistente opslag) — bewust simpel gehouden, zelfde functioneel model als het origineel.
