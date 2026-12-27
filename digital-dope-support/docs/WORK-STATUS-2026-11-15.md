# Werkstatus, 15 november 2026

## Uitgevoerd en gepubliceerd
- **Nieuwe functies (klant + web + support-chat):**
  - Snelle chatberichten (compact menu) met o.a. "Contacteer mij op het volgende WhatsApp-nummer", "Contacteer mij op het volgende telefoonnummer", "Help graag; internetproblemen/websitefout/groenten nodig/antivirus nodig/printer werkt niet/computer is traag", "Bel me terug als het kan".
  - Grappige tekening/achtergrond op het chatscherm (Android Canvas-doodles, web SVG-patroon).
  - Contactknop rechtsboven op Home (bellen/WhatsApp) via nummer uit `appConfig/updates` (`supportPhone`/`supportContact`/`supportWhatsapp`). Knop verschijnt pas wanneer dat veld is ingevuld.
- **Android (kleiner/geoptimaliseerd):** R8 full mode aan, release-ABI’s beperkt tot `arm64-v8a` + `armeabi-v7a` (universal zonder x86_64).
  - ASK FOR HELP **0.17.0 / versionCode 22** (`com.digitaldope.support`): universal ~12 MB, arm64-v8a ~8,3 MB, armeabi-v7a ~6,8 MB.
  - DDA SUPPORT **0.12.0 / versionCode 15** (`com.digitaldope.support.staff`): universal ~13 MB, arm64-v8a ~8,3 MB, armeabi-v7a ~6,9 MB.
  - Gepubliceerd: https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.17.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.12.0
  - Firestore `appConfig/updates` + catalogus gesynchroniseerd via `tools/sync-app-releases.cjs` (0.17.0/22 en 0.12.0/15 met ABI-varianten).
- **Windows/Linux (0.1.2):** `electronLanguages ['en','nl']` + `compression: 'maximum'`; builds bevatten bijgewerkte web-assets.
  - Windows: https://github.com/Deus73/digital-dope-support-downloads/releases/tag/windows-v0.1.2 (`ASK-FOR-HELP-Portable-0.1.2.exe` ~98 MB, zip + checksums)
  - Linux: https://github.com/Deus73/digital-dope-support-downloads/releases/tag/linux-v0.1.2 (`ASK-FOR-HELP-0.1.2-amd64.deb` ~95 MB + checksums)
- **Samsung TV (Tizen) 0.1.2:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/tizen-v0.1.2 (`ASK-HELP-DDA-TV-0.1.2.wgt`)
- **Downloadpagina:** `Deus73/ask-for-help-dda` bijgewerkt en gepusht (https://deus73.github.io/ask-for-help-dda/, commit f321efc, `versions.json`/`index.html` naar 0.17.0/0.12.0/0.1.2; x86_64-APK-links verwijderd). Aankondiging: https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-15
- **Artefacten lokaal:** gekopieerd naar `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/0.17.0`, `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/0.12.0`, en `/home/godlike/Downloads/{ASK-FOR-HELP-Portable-0.1.2.exe,ASK-FOR-HELP-0.1.2-amd64.deb,ASK-HELP-DDA-TV-0.1.2.wgt}`.

## Fixes/validatie tijdens sessie
- Build-fouten opgelost: ontbrekende Compose/canvas-imports en `Icons.Filled.Bolt`-afhankelijkheid in `core/ui/ChatScreen.kt`, `Icon`-import in `app/ui/HomeScreen.kt`, `DdaIcons.Bolt/Phone` toegevoegd, i18n uitgebreid.
- `:core:compileReleaseKotlin` geslaagd; Android release-builds (klant+support, splits) geslaagd. Eerdere groen bevestigde checks uit 14-11: core unit 34, emulator 12/12, web 16/16, Cloudflare 10/10, TV-overlay/emulator rooktests (zie `WORK-STATUS-2026-11-14.md`).

## Nog open / niet hier uitvoerbaar
- **Cloudflare deploy ontbreekt:** `build/cloudflare/site` en `build/cloudflare/secure-worker.mjs` zijn herbouwd met nieuwe webfuncties, maar niet gedeployed naar `ask-for-help-dda-secure` (geen wrangler-auth/`CLOUDFLARE_API_TOKEN` beschikbaar). Bij deploy: route/mTLS/WAF fail-closed houden, geen publieke `workers.dev`/preview.
- **Supportnummer invullen:** `appConfig/updates.supportPhone` (of `supportContact`/`supportWhatsapp`) staat nog niet ingesteld; contactknop op Home verschijnt pas daarna.
- **`help.sluus.nl`** blijft geblokkeerd/niet mTLS-gevalideerd; `sluus.nl` DNS-reconciliatie/migratie niet uitvoeren zonder volledige afstemming (sites/mail intact).
- **Echte apparaten/veld:** iPhone cert/webclip+Firebase-login, update-melding/dedupe/ABI-gedrag op echte toestellen, avatars end-to-end, TV-overlay op echte TV, Windows runtime, Tizen retail signing/install, device uninstall.
- **Overig:** Electron verder verkleinen vereist architectuurwijziging; Firebase Storage/billing, Drive upload E2E, Shizuku-integratie blijven open.

## Aanvulling
- **Firestore `appCatalog` bijgewerkt:** `ask-help-dda-windows`, `ask-help-dda-linux`, `ask-help-dda-tizen` naar 0.1.2-titels/URLs (gecontroleerd). Android `appConfig/updates` + klant/medewerker-catalogus reeds gesynchroniseerd; `supportPhone`/`supportContact`/`supportWhatsapp` nog niet ingevuld.

## Afronding (deploy + config)
- **Cloudflare `ask-for-help-dda-secure` gedeployed:** versie `5bc208ef-ecad-44e5-9eed-cd55a88d1ee1` (2026-11-15) geüpload, gepromoot en actief op route `help.digitaldopeadvisors.com/*` (13 gewijzigde assets). TLS-handshake vraagt clientcertificaat (`Request CERT`); zonder geldig cert: 403/fail-closed (mTLS actief). Nieuwe webfuncties + `supportPhone`-config worden gebruikt na geldige mTLS-toegang.
- **Supportnummer ingesteld:** `appConfig/updates.supportPhone = "+31644308204"`.

## Android update 0.18.0 / 0.13.0 (delen + directe upload)
- **Wijzigingen:** `core/ui/AppsScreen.kt` — bij "App toevoegen" start upload naar Google Drive en aanmaken van downloadlink automatisch direct na bestandselectie (geen aparte uploadknop meer). `app/AndroidManifest.xml` en `staff/AndroidManifest.xml` — `ACTION_SEND` (*/*) intent-filters toegevoegd aan `MainActivity`, zodat ASK FOR HELP en DDA SUPPORT te selecteren zijn als deeldoel in het Android-deelmenu.
- **Beperking:** gedeelde bestanden worden nog niet automatisch doorgestuurd naar een specifieke flow (bijv. chat-bijlage of catalogus-prefill) in de app; de app kan wel als deeldoel gekozen worden.
- **Versies:** ASK FOR HELP Android **0.18.0 / code 23**, DDA SUPPORT Android **0.13.0 / code 16**.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.18.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.13.0 (universal/arm64-v8a/armeabi-v7a + SHA256SUMS).
- **Firestore gesynchroniseerd:** `appConfig/updates` en Android `appCatalog` bijgewerkt naar 0.18.0/23 en 0.13.0/16 via `tools/sync-app-releases.cjs`.
- **Downloadpagina bijgewerkt en live:** `Deus73/ask-for-help-dda` (`versions.json`, `index.html`, `README.md`) → https://deus73.github.io/ask-for-help-dda/ ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-15-android-0.18.0 .
- **Artefacten gekopieerd:** `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.18.0,0.13.0}`.

## Android update 0.19.0 / 0.14.0 (delen → App of profiel toevoegen)
- **Wijziging:** bij delen van een ondersteund app-/profielbestand (APK, `.mobileconfig`, EXE, DEB, WGT) naar ASK FOR HELP of DDA SUPPORT opent de app **Apps → App of profiel toevoegen** en selecteert/verwerkt het gedeelde bestand direct (met automatische upload/downloadlink), conform verzoek.
- **Implementatie:** share-intent afhandeling (`ACTION_SEND`/`EXTRA_STREAM`) in `app/MainActivity.kt` en `staff/MainActivity.kt`; doorgegeven via `AppShell`/`StaffShell` naar `core/ui/AppsScreen.kt` (`pendingAddFileUri`) en automatisch verwerkt in `CatalogEditor`.
- **Versies:** ASK FOR HELP Android **0.19.0 / code 24**, DDA SUPPORT Android **0.14.0 / code 17**.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.19.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.14.0 (universal/arm64-v8a/armeabi-v7a + SHA256SUMS).
- **Firestore gesynchroniseerd:** `appConfig/updates` en Android `appCatalog` bijgewerkt naar 0.19.0/24 en 0.14.0/17.
- **Downloadpagina bijgewerkt en live:** https://deus73.github.io/ask-for-help-dda/ (`Deus73/ask-for-help-dda`) ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-15-android-0.19.0 .
- **Artefacten gekopieerd:** `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.19.0,0.14.0}`.

## Doorontwikkeling (lokaal, nog niet gepubliceerd)
- **Shizuku-grondslag (apart, officieel):** nieuwe sectie in profiel (naast Termux) met statusdetectie (`moe.shizuku.privileged.api`), duidelijke toestemming/informatie, en alleen officiële bronnen/links (https://shizuku.rikka.app/download/, https://github.com/RikkaApps/Shizuku/releases). Geen automatische installatie, geen beta-keuze, geen automatische de-installatie.
  - `core/src/main/java/com/digitaldope/support/shizuku/Shizuku.kt`
  - `core/src/main/java/com/digitaldope/support/ui/ShizukuSection.kt`
  - `core/src/main/java/com/digitaldope/support/ui/ProfileScreen.kt`
  - `core/src/main/java/com/digitaldope/support/i18n/Language.kt`
- **Buildcontrole:** `:core:compileReleaseKotlin :app:compileReleaseKotlin :staff:compileReleaseKotlin` geslaagd (lokaal). Nog geen versie-bump/build/release/sync/publicatie voor deze wijziging.

## Android update 0.20.0 / 0.15.0 (Shizuku-sectie, officiële bronnen)
- **Wijziging:** aparte **Shizuku**-sectie in Profiel (naast Termux, niet op TV) met installatiedetectie (`moe.shizuku.privileged.api`), duidelijke toelichting, en alleen officiële RikkaApps-bronnen: https://shizuku.rikka.app/download/ en https://github.com/RikkaApps/Shizuku/releases. Geen automatische installatie/update/beta-keuze en geen automatische de-installatie.
- **Bestanden:** `core/src/main/java/com/digitaldope/support/shizuku/Shizuku.kt`, `core/src/main/java/com/digitaldope/support/ui/ShizukuSection.kt`, `core/src/main/java/com/digitaldope/support/ui/ProfileScreen.kt`, `core/src/main/java/com/digitaldope/support/i18n/Language.kt`.
- **Versies:** ASK FOR HELP Android **0.20.0 / code 25**, DDA SUPPORT Android **0.15.0 / code 18**.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.20.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.15.0 (universal/arm64-v8a/armeabi-v7a + SHA256SUMS).
- **Firestore gesynchroniseerd:** `appConfig/updates` en Android `appCatalog` bijgewerkt naar 0.20.0/25 en 0.15.0/18.
- **Downloadpagina bijgewerkt en live:** https://deus73.github.io/ask-for-help-dda/ (`Deus73/ask-for-help-dda`) ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-15-android-0.20.0 .
- **Artefacten gekopieerd:** `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.20.0,0.15.0}`.

## Android update 0.22.0 / 0.16.0 (installatiehulp-link voor .mobileconfig)
- **Wijziging:** bij `.mobileconfig`-profielen in Apps/appstore (catalogusdetails) toont de app nu een knop **"Installatiehulp openen"** naar `https://deus73.github.io/mobileconfig-installer/` (naast bestaande profiel-/browseracties), ter ondersteuning van handmatige iOS-profielinstallatie. iOS-profielen kunnen niet stilzwijgend in-app worden geïnstalleerd.
  - `core/src/main/java/com/digitaldope/support/ui/CatalogRow.kt`
  - `core/src/main/java/com/digitaldope/support/i18n/Language.kt`
- **Versies:** ASK FOR HELP Android **0.22.0 / code 27** (`com.digitaldope.support`), DDA SUPPORT Android **0.16.0 / code 19** (`com.digitaldope.support.staff`).
- **Release-builds:** `:app:assembleRelease -PsplitApks` en staff-release-APK’s gebouwd (universal/arm64-v8a/armeabi-v7a). Artefacten gekopieerd naar `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.22.0,0.16.0}`.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.22.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.16.0 (APK’s + SHA256SUMS).
- **Downloadpagina bijgewerkt en gepusht:** `Deus73/ask-for-help-dda` (`versions.json`, `index.html`, `README.md`, commit `276d598`) → https://deus73.github.io/ask-for-help-dda/ ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-16-android-0.22.0 .
- **Firestore-sync niet uitgevoerd:** `node tools/sync-app-releases.cjs` kon niet draaien in deze omgeving (`node: opdracht niet gevonden`). `appConfig/updates` en `appCatalog` moeten nog gesynchroniseerd worden naar 0.22.0/27 en 0.16.0/19 (vereist Node + firebase-tools/Firestore-toegang).

## Android update 0.21.0 (ASK FOR HELP, Shizuku-controle-info)
- **Wijziging (op verzoek in klant-app ASK FOR HELP):** Shizuku-sectie toont bij geïnstalleerde app nu pakketnaam, versie(naam/code) en installatiebron (indien beschikbaar), met expliciete instructie om zelf te controleren dat het de officiële RikkaApps-app is en compatibiliteit met Android te beoordelen. Alleen officiële bronnen; geen automatische installatie/update/beta/de-installatie.
- **Versie:** ASK FOR HELP Android **0.21.0 / code 26** (`com.digitaldope.support`). DDA SUPPORT blijft op **0.15.0 / code 18** (wijziging zit in gedeelde code maar is niet als nieuwe staff-release gepubliceerd).
- **Release gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.21.0 (universal/arm64-v8a/armeabi-v7a + SHA256SUMS).
- **Firestore gesynchroniseerd:** `appConfig/updates` en klant-`appCatalog` bijgewerkt naar 0.21.0/26; staff ongewijzigd (0.15.0/18).
- **Downloadpagina bijgewerkt en live:** https://deus73.github.io/ask-for-help-dda/ (`Deus73/ask-for-help-dda`) ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-15-android-0.21.0 .
- **Artefacten gekopieerd:** `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/0.21.0`.

## Android update 0.23.0 / 0.17.0 (gecontroleerd, versie-bump, publicatie + melding)
- **Controle:** code nagekeken en compile-checks uitgevoerd voor beide apps (`:core:compileDebugKotlin :app:compileDebugKotlin :staff:compileDebugKotlin` geslaagd). Geen nieuwe functionele codewijzigingen toegevoegd; bestaande `.mobileconfig`-installatiehulp in Apps/appstore behouden.
- **Versies:** ASK FOR HELP Android **0.23.0 / code 28**, DDA SUPPORT Android **0.17.0 / code 20**.
- **Release-builds:** `:app:assembleRelease :staff:assembleRelease -PsplitApks` geslaagd (universal/arm64-v8a/armeabi-v7a). Artefacten gekopieerd naar `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.23.0,0.17.0}`.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.23.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.17.0 (APK’s + SHA256SUMS).
- **Downloadpagina bijgewerkt en gepusht:** `Deus73/ask-for-help-dda` (`versions.json`, `index.html`, `README.md`, commit `544fb96`) → https://deus73.github.io/ask-for-help-dda/ ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-18-android-0.23.0 .
- **Melding/update doorgestuurd (Firestore):** `tools/sync-app-releases.cjs` uitgevoerd met `/home/godlike/.nvm/versions/node/v24.15.0/bin/node` → `ASK HELP DDA 0.23.0` en `DDA SUPPORT 0.17.0` gecontroleerd en gesynchroniseerd; `appConfig/updates` en `appCatalog` bijgewerkt.
- **Opmerking:** `digital-dope-support` in deze workspace is geen git-repo; versiebumps/wijzigingen zijn lokaal in deze kopie doorgevoerd en als releases gepubliceerd, maar niet naar een bron-repo gepusht. Runtime-tests op echte apparaten/emulatoren niet uitgevoerd in deze sessie.

## Android update 0.24.0 / 0.18.0 (Android TV-categorie, Drive-structuur, openen/installeren, omschrijvingen)
- **Wijzigingen (core/app/staff):**
  - Nieuwe cataloguscategorie **Android TV (APK)** (`apk_tv`) naast Android, zichtbaar als aparte sectie in Apps/app store (onder Android). Installatie/update/de-installatie/versiecontrole werken als APK.
  - **Drive-structuur voor catalogus-uploads:** nieuwe uploads gaan naar `Digital Dope Support/DDA App Store/<type>` met o.a. `Android (APK)`, `Android TV (APK)`, `Windows (EXE)`, `Linux (DEB)`, `Apple (profielen)`, `Samsung TV (WGT)`.
  - **App openen:** knop in catalogusdetails voor geïnstalleerde Android/Android TV-apps (via launch intent van pakket).
  - **APK-installatie:** installer-intent probeert de systeem package installer direct te targeten (minder “openen met”-keuzes waar mogelijk); Android-installatiebevestiging/toestemming blijft nodig.
  - **App-omschrijving ophalen:** bij bekende pakketnaam (APK) knop om beschrijving op te halen (best-effort: F-Droid API/pagina, Appteka/Play Store meta-omschrijving indien beschikbaar).
  - Editor: bij gekozen `.apk`-bestand kan staff **Android (APK)** of **Android TV (APK)** kiezen vóór upload/publicatie.
  - Bestanden o.a.: `core/.../catalog/AppCatalog.kt`, `core/.../drive/DriveService.kt`, `core/.../ui/AppsScreen.kt`, `core/.../ui/CatalogRow.kt`, `core/.../i18n/Language.kt`.
- **Versies:** ASK FOR HELP Android **0.24.0 / code 29**, DDA SUPPORT Android **0.18.0 / code 21**.
- **Controle:** `:core:compileDebugKotlin :app:compileDebugKotlin :staff:compileDebugKotlin` geslaagd.
- **Release-builds:** `:app:assembleRelease :staff:assembleRelease -PsplitApks` geslaagd (universal/arm64-v8a/armeabi-v7a). Artefacten gekopieerd naar `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.24.0,0.18.0}`.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.24.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.18.0 (APK’s + SHA256SUMS).
- **Downloadpagina bijgewerkt en gepusht:** `Deus73/ask-for-help-dda` (`versions.json`, `index.html`, `README.md`, commit `0533a67`) → https://deus73.github.io/ask-for-help-dda/ ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-19-android-0.24.0 .
- **Melding/update doorgestuurd (Firestore):** `tools/sync-app-releases.cjs` uitgevoerd met `/home/godlike/.nvm/versions/node/v24.15.0/bin/node` → `ASK HELP DDA 0.24.0` en `DDA SUPPORT 0.18.0` gecontroleerd en gesynchroniseerd; `appConfig/updates` en `appCatalog` bijgewerkt.
- **Opmerkingen:** handmatig in Drive aangemaakte mappen worden niet automatisch als app-store-items gesynchroniseerd (catalogus blijft Firestore-gedreven; auto-sync vereist aparte Drive→Firestore-sync met rechten/conventie). Play Store/Appteka-omschrijvingen zijn best-effort (geen officiële API/scraping-beperkingen). `digital-dope-support` in deze workspace is geen git-repo; wijzigingen zijn lokaal in deze kopie en gepubliceerd als releases. Runtime-tests op echte apparaten/emulators niet uitgevoerd in deze sessie.

## Android update 0.25.0 / 0.19.0 (Termux-profiel, apk_tv-opslagfix)
- **Wijzigingen:**
  - Profiel: **“Termux-commando’s”** verplaatst naar binnen de **Termux**-sectie (`core/.../ui/ProfileScreen.kt`, `core/.../ui/TermuxSection.kt`).
  - **Firestore-regels gedeployed:** `firestore.rules` bijgewerkt zodat `appCatalog.kind` ook `apk_tv` toestaat (fix voor “opslaan mislukt” bij wijzigen van bestaand item naar Android TV APK), gedeployed naar `digital-dope-advisors-support`.
- **Versies:** ASK FOR HELP Android **0.25.0 / code 30**, DDA SUPPORT Android **0.19.0 / code 22**.
- **Controle:** `:core:compileDebugKotlin :app:compileDebugKotlin :staff:compileDebugKotlin` geslaagd.
- **Release-builds:** `:app:assembleRelease :staff:assembleRelease -PsplitApks` geslaagd (universal/arm64-v8a/armeabi-v7a). Artefacten gekopieerd naar `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.25.0,0.19.0}`.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.25.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.19.0 (APK’s + SHA256SUMS).
- **Downloadpagina bijgewerkt en gepusht:** `Deus73/ask-for-help-dda` (`versions.json`, `index.html`, `README.md`, commit `d329c5d`) → https://deus73.github.io/ask-for-help-dda/ ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-19-android-0.25.0 .
- **Melding/update doorgestuurd (Firestore):** `tools/sync-app-releases.cjs` uitgevoerd met `/home/godlike/.nvm/versions/node/v24.15.0/bin/node` → `ASK HELP DDA 0.25.0` en `DDA SUPPORT 0.19.0` gecontroleerd en gesynchroniseerd; `appConfig/updates` en `appCatalog` bijgewerkt.
- **Opmerking:** `digital-dope-support` in deze workspace is geen git-repo; wijzigingen zijn lokaal in deze kopie en als releases gepubliceerd. Runtime-tests op echte apparaten/emulators niet uitgevoerd in deze sessie.


## Android update 0.26.0 / 0.20.0 (categorieën, downloadstatistieken, verwijderen/herstellen, .mobileconfig-info)
- **Wijzigingen (core/app/staff):**
  - Nieuwe cataloguscategorieën **Android Adult** (`apk_adult`) en **Android Rooting** (`apk_rooting`) als APK-categorieën (weergave/sectie, uploadmap, installatie, updatecontrole, openen, de-installeren). Staff kan apps in de editor naar deze categorieën plaatsen.
  - **Downloadstatistieken:** per app wordt `downloads` bijgehouden en voor alle gebruikers getoond in lijst/detail; teller wordt best-effort verhoogd bij download/installatie/open-acties vanuit de appstore.
  - **Verwijderen uit appstore:** dubbele bevestiging en **soft delete** (vermelding herstelbaar). Medewerkers zien “Verwijderde apps (herstelbaar)” en kunnen herstellen. Firestore-regels uitgebreid voor `downloads/deleted/deletedAt/deletedBy`, `apk_adult/apk_rooting`, en +1 download-increment door ingelogde gebruikers.
  - **.mobileconfig-upload:** bij kiezen/uploaden van `.mobileconfig` worden naam/omschrijving best-effort uit het plist-bestand ingevuld (PayloadDisplayName/Description/Organization/Identifier/payloads).
  - **Omschrijving ophalen:** APKMirror toegevoegd als best-effort bron (naast F-Droid/Play Store/Appteka). Aurora Store niet als publieke scrape-bron toegevoegd (client voor Play Store, geen betrouwbaar openbaar web-endpoint).
  - **Updateweergave:** na (de-)installatie/update wordt installatiestatus ververst en beschikbare updates opnieuw bepaald voor betere weergave van update/geïnstalleerd.
  - **Achtergrondactiviteit:** ondergebracht bij **Instellingen en toestemmingen** (klant: `app/.../ui/SettingsScreen.kt`; medewerker/core-profiel: `core/.../ui/ProfileScreen.kt`).
  - `tools/sync-app-releases.cjs` aangepast met `updateMask` om extra catalogusvelden (o.a. downloads/deleted) niet te overschrijven bij sync.
- **Versies:** ASK FOR HELP Android **0.26.0 / code 31**, DDA SUPPORT Android **0.20.0 / code 23**.
- **Controle:** `:core:compileDebugKotlin :app:compileDebugKotlin :staff:compileDebugKotlin` en release-builds geslaagd (universal/arm64-v8a/armeabi-v7a). APK-versies geverifieerd met `aapt2`. Lint vital checks onderdeel van release-taken.
- **Release-builds:** artefacten gekopieerd naar `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.26.0,0.20.0}` met `SHA256SUMS`.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.26.0 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.20.0 .
- **Downloadpagina bijgewerkt en gepusht:** `Deus73/ask-for-help-dda` (`versions.json`, `index.html`, `README.md`, commit `8ab1317`) → https://deus73.github.io/ask-for-help-dda/ ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-19-android-0.26.0 .
- **Melding/update doorgestuurd (Firestore):** `tools/sync-app-releases.cjs` uitgevoerd met `/home/godlike/.nvm/versions/node/v24.15.0/bin/node` → `ASK HELP DDA 0.26.0` en `DDA SUPPORT 0.20.0` gecontroleerd en gesynchroniseerd; `appConfig/updates` en `appCatalog` bijgewerkt.
- **Firestore-regels:** gedeployed naar `digital-dope-advisors-support` (nieuwe kinds, download-increment, soft-delete/herstelvelden).
- **Opmerkingen:** geen bestaande catalogusitems automatisch naar Android Adult verplaatst (geen duidelijke 18+/porno/sex-match op basis van titel/omschrijving/pakketnaam gevonden); medewerkers kunnen dit handmatig toewijzen. Downloadtellers starten op 0 voor bestaande items zonder veld. `digital-dope-support` in deze workspace is geen git-repo; wijzigingen zijn lokaal en als releases gepubliceerd. Runtime-tests op echte apparaten/emulators niet uitgevoerd in deze sessie.


## Android update 0.26.1 / 0.20.1 (fix omschrijving ophalen)
- **Wijziging:** “app-omschrijving ophalen” filtert nu ongeldige/algemene zoekresultaten (o.a. APKMirror-zoekpagina’s zoals “You searched for…” / generieke taglines) en accepteert APKMirror-zoek-URL’s niet meer als bron voor beschrijvingen (`core/.../ui/AppsScreen.kt`).
- **Versies:** ASK FOR HELP Android **0.26.1 / code 32**, DDA SUPPORT Android **0.20.1 / code 24**.
- **Controle:** `:core:compileDebugKotlin :app:compileDebugKotlin :staff:compileDebugKotlin` en `:app:assembleRelease :staff:assembleRelease -PsplitApks` geslaagd; APK-versies geverifieerd.
- **Release-builds:** `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/{0.26.1,0.20.1}` met `SHA256SUMS`.
- **Releases gepubliceerd:** https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v0.26.1 en https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v0.20.1 .
- **Downloadpagina bijgewerkt en gepusht:** `Deus73/ask-for-help-dda` (`versions.json`, `index.html`, `README.md`, commit `8e452b1`) → https://deus73.github.io/ask-for-help-dda/ ; aankondiging https://github.com/Deus73/ask-for-help-dda/releases/tag/updates-2026-11-19-android-0.26.1 .
- **Melding/update doorgestuurd (Firestore):** `appConfig/updates` en `appCatalog` gesynchroniseerd en geverifieerd (lokale APK-metadata) → `ASK HELP DDA 0.26.1 (32)` en `DDA SUPPORT 0.20.1 (24)`.
- **Opmerking:** `digital-dope-support` in deze workspace is geen git-repo; wijzigingen zijn lokaal en als releases gepubliceerd.
