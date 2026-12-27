# Werkstatus, 14 november 2026

## Bewezen

- Gepubliceerd: Android klant 0.14.0/code 19 en medewerker 0.9.0/code 12.
- Firebase-emulatortests: 12/12 geslaagd. Log: `/tmp/opencode/dda-emulator-tests.log`. Inclusief foto-autorisatie en webregistratie/chat/accountverwijdering.
- Webclient-unit-/statische tests: 16/16 geslaagd.
- Android releasebuild geslaagd met universele en drie ABI-APK's per app. Alle 34 core-unit-tests geslaagd.
- De ondertekening van alle acht nieuwe APK's komt overeen met beide eerder gepubliceerde APK's: certificaat-SHA256 `8919467b223347a99ac01517cf8c80e37fda3f73857796c031664501de9a4bdc`.
- Universeel: klant 17.971.070 bytes (22,9% kleiner), medewerker 18.020.738 bytes (23,1% kleiner) ten opzichte van de voorgaande universele releases. ABI-specifiek: ongeveer 7,1 tot 8,7 MB. Geen snelheidswinst claimen zonder startupmetingen.
- Acht lokale testbuilds met checksums staan onder `/home/godlike/Downloads/ASK-FOR-HELP-testbuilds/`; deze zijn nadrukkelijk niet als releases gepubliceerd.
- Klant-APK's 0.14.0, 0.15.0 universeel en 0.15.0 x86_64 zijn achtereenvolgens met behoud van data op emulator-5560 geïnstalleerd en gestart. Vijf process-cold starts per build: mediaan respectievelijk 2353 ms, 1330 ms en 1251 ms. Bron: `build/android-startup-comparison.json`. Dit is een beperkte emulatormeting, geen bewijs voor alle echte toestellen.
- De geteste avatarregels zijn succesvol naar productie uitgerold. Log: `/tmp/opencode/dda-avatar-rules-deploy.log`.
- Certificaatgate-tests: 8/8 geslaagd. Dit zijn lokale tests, geen bewijs van werkende mTLS op het domein.
- Het versiearchief heeft 23 historische releases aan de productie-appcatalogus toegevoegd, met behoud van handmatige vermeldingen. De oudere apps kunnen die nog verbergen via hun bestaande nieuwste-versiefilter; de nieuwe archiefweergave is nog niet uitgebracht.
- Pages runtime staat op Fail closed. Zonder certificaat geven beide help-hosts HTTP 403; het pages.dev-adres weigert ook toegang.

## Nog niet uitgebracht

Android klant 0.15.0/code 20 en medewerker 0.10.0/code 13: release-optimalisatie, ABI-splits, TV-overlay, updatemeldingen, chatfoto's en versiearchief. Niet als gepubliceerd presenteren voordat builds, installatie en functietests zijn geslaagd.

De oorspronkelijke build en een hervatting zijn door sessieherstarts onderbroken. Een achtergebleven dubbele build is gestopt. De losgekoppelde build met maximaal twee workers is inmiddels geslaagd (exitcode 0):

- PID-bestand: `/tmp/opencode/dda-build-detached.pid`
- Log: `/tmp/opencode/dda-build-detached.log`
- Exitcode bij einde: `/tmp/opencode/dda-build-detached.exit`
- De emulator `emulator-5560` is na een gerichte reconnect weer bereikbaar. Nieuwe uiTest-APK en test-APK zijn geïnstalleerd; instrumentatietests lopen. Log: `/tmp/opencode/dda-ui-tests-optimized.log`.
- Eerste instrumentatieronde: drie bestaande UI-tests geslaagd; de overlay was boven Instellingen verborgen. Een gerichte launchertest bewees zichtbaarheid en Terug, maar ontdekte ontbrekende initiële knopfocus in touch mode. `isFocusableInTouchMode` is toegevoegd; herbouw en herhaling lopen. De eerder gekopieerde testbuilds bevatten die laatste correctie nog niet.
- Gerichte test met geweigerde systeem-overlaytoestemming geslaagd: ook met app-opt-in wordt geen venster toegevoegd.
- Na de focuscorrectie slaagt de gerichte launchertest: zichtbaar boven een andere app, Terug sluit en OK op de initieel gefocuste sluitknop sluit. Log: `/tmp/opencode/dda-overlay-focus-test.log`.
- Releaseherbouw met focuscorrectie geslaagd; log `/tmp/opencode/dda-release-focus-fixed.log`. Alle acht APK's zijn opnieuw gecontroleerd op pakket, versiecode, niet-debuggable status en bestaande ondertekening. De testbuilds en checksums in Downloads zijn bijgewerkt. Definitieve kandidaatgroottes universeel: klant 17.970.974 bytes, medewerker 18.020.726 bytes.
- Testbron is uitgebreid met een echte 60-seconden-timeouttest en screenshotregistratie; die twee uitbreidingen zijn nog niet uitgevoerd.

De versiearchiefsynchronisatie is geslaagd:

- Log: `/tmp/opencode/dda-history-sync.log`
- Exitcode bij einde: `/tmp/opencode/dda-history-sync.exit`

## Nog afwerken

- Test release-APK's, ondertekening, groottes en startup; test overlay boven een andere app met toestemming geweigerd/toegestaan/ingetrokken, afstandsbediening en opruimen bij uitloggen.
- Test updatemelding en actie, zonder dubbele melding bij gelijktijdige voorgrond-/servicewaarnemers. De waarnemers delen nu een mutex.
- Publiceer nieuwe APK's pas na validatie; synchroniseer daarna universele en ABI-updateverwijzingen.
- Test chatfoto's tussen twee echte accounts met de nieuwe apps; de geteste avatarregels staan al in productie.
- Rond OS-logo's en archiefweergave af en test alle bestaande thema's.
- Publiceer de aparte GitHub-downloadpagina met actuele downloads en echte screenshots.
- Desktop/Tizen 0.2.0 bouwen en testen; Windows runtime en Samsung retail-ondertekening vereisen aanvullende validatie.
- Afzonderlijke Shizuku-manager en Drive-uploadtest blijven open.

## Webappblokkades

Een geldig clientcertificaat werkt nog niet via de Pages-custom-domainopzet. De TLS-test ontving geen CertificateRequest. De certificaatcontrole wordt niet omzeild.

Een Worker-configuratie met `run_worker_first: true` is voorbereid in `cloudflare/wrangler.jsonc`, zonder live routes. De routes moeten alleen help-verkeer raken. De Cloudflare Pages-dashboardtab is na de herstart teruggekeerd naar de loginpagina.

`help.sluus.nl` blijft dicht totdat certificaatvalidatie aan die kant geregeld is. Verplaats de sluus.nl-nameservers niet: de DNS-reconciliatie is onvolledig. Bestaande websites en mail moeten intact blijven.

Maak persoonlijke mobileconfig-profielen alleen privé. De privésleutel blijft in de OS-keyring. Een echte iPhone-test voor Safari/webclip en Firebase-login is nog nodig.


## Verdere voortgang (zelfde sessie)

- TV-overlay: zichtbaarheid boven de launcher, sluiten met Terug en met gefocuste OK-knop, weigering bij ontbrekende systeemtoestemming en automatische sluiting na 60 seconden getest op emulator-5560. Screenshot: `build/tv-overlay-emulator-2026-11-14.png`. Log: `/tmp/opencode/dda-overlay-complete-tests.log`.
- Beveiligde webclient-Worker `ask-for-help-dda-secure` gepubliceerd met dezelfde certificaatgate en ingebouwde assets. Alleen route `help.digitaldopeadvisors.com/*` (fail closed) toegevoegd; publieke `workers.dev`/preview-URL's uitgeschakeld. Geüploade Workerbron exact gecontroleerd tegen de lokale bundel.
- DNS `digitaldopeadvisors.com`: uitsluitend `help.digitaldopeadvisors.com` gewijzigd van `CNAME ask-for-help-dda.pages.dev` (proxied) naar `AAAA 100::` (proxied) voor de Worker-route. Alle andere 11 records ongewijzigd gecontroleerd. Terugrol: alleen dat help-record herstellen naar de Pages-CNAME.
- Privé installatieprofiel lokaal aangemaakt met certificaat en beginschermkoppeling: `/home/godlike/Downloads/ASK-FOR-HELP-prive/ASK-FOR-HELP-owner-2026-11-14.mobileconfig` (niet delen/publiceren). Firebase-aanmelding blijft vereist.

## Openstaande punten

- **DDA-webapp certificaatttoegang werkt live (gecontroleerd):** oorzaak was dat `help.digitaldopeadvisors.com` nog als (inactief) Pages custom domain op `ask-for-help-dda` stond, waardoor de edge geen clientcertificaat opvroeg. Na verwijderen van dat Pages custom domain (DNS `AAAA 100::` proxied bleef intact, overige DDA-records ongewijzigd) vraagt de edge een clientcertificaat (`Request CERT`) en is mTLS actief. WAF custom rule "Enforce mTLS authentication [Template]" actief en beperkt tot `http.host eq "help.digitaldopeadvisors.com"` (Block bij niet-geverifieerd certificaat). Controle: zonder certificaat 403 (fail closed), met geldig certificaat 200 + webapp HTML/assets. Nog te testen op echte iPhone (Safari/webclip-profielselectie, Firebase-login).
- **Sluus.nl:** `help.sluus.nl` blijft geblokkeerd maar niet volledig certificeerbaar; zone niet gemigreerd, DNS-reconciliatie onvolledig. Niet verzwakken.
- **Echte iPhone-test:** Safari/webclip-profielselectie en Firebase-login nog niet getest.
- **Android gepubliceerd:** 0.15.0/0.10.0 (universeel + arm64-v8a/armeabi-v7a/x86_64) geüpload naar GitHub releases, catalogus en updateverwijzingen gesynchroniseerd. Gevalideerd: build/unit/backend/web/UI/overlaytests, ondertekening, versies, grootte, beperkte emulator-start en rookstart. Volledige end-to-end update-melding/deduplicatie/architectuurkeuze en gedrag op echte apparaten blijven aanvullend te verifiëren.
- **Chatfoto's productie:** regels uitgerold, maar eind-tot-eind met nieuwe apps tussen echte accounts nog testen.
- **GitHub-downloadpagina, desktop 0.2.0, Tizen retail-ondertekening/installatie, Shizuku, Drive-upload:** niet afgerond.
