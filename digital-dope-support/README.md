# Digital Dope Advisors SUPPORT

Gratis supportplatform voor een kleine groep: chat, bestanden, notities en
schermdeling met bediening op afstand. Twee Android-apps op één backend:

- **ASK HELP DDA** (klant-app, `com.digitaldope.support`, map `app/`): chatten met support,
  bestanden sturen, notities, en je scherm laten bekijken door support (na jouw toestemming).
- **DDA SUPPORT** (medewerker-app, `com.digitaldope.support.staff`, map `staff/`): wachtrij met
  gesprekken, gebruikerslijst met online-status (chatten of helpen vanuit de lijst), het scherm
  van een klant bekijken en bedienen, notities en bestanden.

Gedeelde code (login, chat, tickets, notities, Google Drive, thema, schermdeling-signalering)
staat in de module `core/`. Beide apps gebruiken die.

## Modules

| Map | Wat | Application ID |
|---|---|---|
| `core/` | Gedeelde code en schermen | (bibliotheek) |
| `app/` | Klant-app, met schermdeling als host en meldingen | `com.digitaldope.support` |
| `staff/` | Medewerker-app, alleen kijken en bedienen | `com.digitaldope.support.staff` |
| `tizen/` | Tv-versie van de klant-app (Samsung 2020) | `DdaAskHelp.AskHelpDDA` |
| `ios/` | iOS-versie van de klant-app (WKWebView-shell) | `com.digitaldope.askhelpdda` |

## Stand van zaken

Actuele versies: ASK HELP DDA **0.13.0**, DDA SUPPORT **0.8.0**,
ASK HELP DDA TV **0.1.0** (Tizen 5.5/6.0) en de iOS-shell **0.1.0** (bron;
nog niet op een Mac gebouwd).

Windows-klantapp: **ASK FOR HELP 0.1.0**, draagbare x64-proefversie met dezelfde
Firebase-backend. Geen medewerkers-app. Zie [windows/README.md](windows/README.md)
en [de uitgevoerde controles](windows/TESTING.md). Nog niet op Windows zelf getest.
Beide Android-apps hebben een gedeelde **Apps**-tab voor APK's en Apple-configuratieprofielen.
Support beheert de lijst; klanten kunnen direct de Android-installatie starten en links delen.
Updates controleren vergelijkt de nieuwste catalogusversie met geïnstalleerde apps.
De Apps-lijst en gebruikerslijst zijn compact; support kan direct een klantaccount
aanmaken met een wachtwoordmail. Achtergrondmodus en autostart staan in Profiel.
Zie [Apps toevoegen en installeren](docs/apps-catalog.md).

### Tv-app

Voor Samsung-tv's uit 2020 is er een Tizen-versie van de klant-app: inloggen,
gesprekken, chatten en antwoorden ontvangen met de afstandsbediening. Foto's,
bestanden en schermdeling blijven op telefoon/tablet. Installatie op een
retail-tv vereist een Samsung-certificaat; bouwen en ondertekenen staat in
[Tv-versie (Tizen)](docs/tizen.md).

### iOS-app

Voor iPhone en iPad is er een klantversie van **ASK HELP DDA** als WKWebView-shell
rond de webapp. Inloggen, chat, notities, bijlagen, profiel en de Apps-tab werken;
APK-installatie, Termux en schermdeling zijn Android-only. De app is nog niet op
een Mac gecompileerd of ondertekend. Bouwen, Firebase Storage/CORS en de
pariteitsmatrix staan in [iOS-app](docs/ios.md).

### Klant-app

- [x] Firebase-project `digital-dope-advisors-support` (Spark, gratis), locatie `eur3` (Europa)
- [x] Inloggen met e-mail en wachtwoord; account aanmaken met een uitnodigingscode (één keer te gebruiken)
- [x] Veiligheidsregels: eerst lezen en bevestigen; herhaalde waarschuwingen kun je uitzetten
- [x] Chat met support: tekst live, tickets met status, bijlagen via Google Drive (na bevestiging), foto's en video's maken en versturen, gesprek sluiten
- [x] Gesprek verwijderen met bevestiging, voor jou én voor support (het gesprek en alle berichten verdwijnen)
- [x] Notities: maken, bewerken, zoeken, automatisch bewaren, koppelen aan een ticket, verwijderen met bevestiging
- [x] Notities delen met een andere gebruiker via een deelcode (ontvanger ziet alleen-lezen)
- [x] Google Drive: uploaden naar de map "Digital Dope Support", delen per link of e-mailadres (scope `drive.file`)
- [x] Scherm delen met support: de klant geeft toestemming, zichtbare melding met stopknop
- [x] Bediening op afstand: tikken, vegen, Terug en Home (getest gsm → emulator, vorige ronde)
- [x] Instellingen: meldingen, toegankelijkheid, vertrouwde personen (intrekken), uitloggen
- [x] Donker (standaard), licht of systeem

### Medewerker-app

- [x] Inloggen; alleen accounts met het supportvlag komen binnen, andere krijgen "Geen toegang"
- [x] Wachtrij met filters "Te doen", "Alle open" en "Gesloten"; wachtend op support eerst
- [x] Gebruikers: alle klanten en medewerkers met naam, e-mail en online-status; online eerst. Chatten (het
  bestaande open gesprek wordt hergebruikt, anders start er een) of Helpen (het scherm van die klant bekijken)
- [x] Gesprek verwijderen met bevestiging (ook voor de klant)
- [x] Foto's en video's maken en versturen in het gesprek, met dezelfde bevestiging en Google Drive-link als een bestand
- [x] Termux-commando's: bibliotheek met 317 commando's uit de handleiding. Kopiëren, in Termux zetten (niet uitvoeren; je drukt zelf op Enter) of alleen-lezen aan de klant vragen
- [x] Gesprek oppakken en vrijgeven; wacht op klant; sluiten en heropenen
- [x] Klantgegevens (e-mailadres) bij het gesprek
- [x] Scherm van de klant bekijken, met de deelcode al ingevuld uit het gesprek (getest: live beeld)
- [x] Notities, bestanden en profiel
- [ ] Meldingen bij nieuwe berichten (zie beperkingen: nu moet de app open zijn)
- [ ] Bedienen van de klant opnieuw getest na deze wijziging

## Medewerkers instellen

Een medewerker is een account met een document `presence/{uid}` waarin het veld `support`
op `true` staat. Dat zet je alleen zelf in de Firebase-console; de app kan het niet zelf
zetten (de regels verbieden dat).

1. Maak het account aan. Dat kan in de klant-app met een uitnodigingscode, of in
   Firebase Authentication.
2. Laat de medewerker eenmaal inloggen (in de medewerker-app of de klant-app), zodat het
   document `presence/{uid}` bestaat.
3. Firebase-console → Firestore → `presence` → dat document → veld `support` (boolean) = `true`.
4. Daarna ziet de medewerker de wachtrij, en klanten zien "Support is online" zolang de
   medewerker-app draait.

De medewerker-app stuurt elke minuut een signaal zolang het proces draait. Is de app
afgesloten, dan telt de medewerker na 3 minuten als offline.

## Het gesprek, van begin tot eind

1. De klant tikt op **Chat starten**. Het gesprek krijgt de deelcode van de klant mee.
2. De medewerker ziet het in de wachtrij met status "Antwoord nodig".
3. De medewerker tikt op **Oppakken**, het gesprek is dan van die medewerker.
4. Een antwoord zet de status op "Wacht op jouw antwoord" (klant), en het bericht komt live binnen.
5. Met **Scherm bekijken** vraagt de medewerker om het scherm van de klant (zie hieronder).
6. Het gesprek wordt gesloten met **Sluiten**, door de medewerker of door de klant.

Statussen: Open, Antwoord nodig (wacht op support), Wacht op klant, Gesloten.
De klant ziet "Wacht op jouw antwoord", de medewerker "Wacht op klant".

## Scherm bekijken door support

1. De medewerker tikt op **Scherm bekijken**. De deelcode van de klant staat er al in.
2. De klant krijgt een melding "Verzoek om hulp". De eerste keer tikt de klant op **Toestaan**.
   Daarna verbindt dezelfde medewerker zonder vraag.
3. Android vraagt altijd om toestemming om het scherm op te nemen. Die stap kan de app niet overslaan.
4. Zolang het scherm wordt gedeeld, staat er op het toestel van de klant een melding met een stopknop.
5. Bedienen vraagt een aparte toestemming. Op het toestel van de klant moet dan de toegankelijkheid
   van de klant-app aanstaan.

## Notities: hoe het werkt

- Elke gebruiker krijgt een deelcode bij registratie (te zien op het profiel).
- Om een notitie te delen: open de notitie, vul de deelcode van de ontvanger in, tik op **Delen**.
- De ontvanger ziet de notitie onder "Gedeeld met mij", alleen om te lezen.
- Intrekken kan de eigenaar altijd per persoon.
- **Let op:** notities staan in Firestore, versleuteld door Google, maar niet eind-tot-eind.
  Firebase kan de tekst dus wel lezen. Voor echt privé-materiaal moet eind-tot-eind
  versleuteling nog gebouwd worden (zie de Keybase-les).

## Uitnodigingscodes toevoegen

Vanuit DDA SUPPORT: **Gebruikers → Codes maken → Nieuwe uitnodigingscode**.
Daar kun je ongebruikte uitnodigingen intrekken en een klant een nieuwe deelcode geven.

In Firestore: collectie `invites`, één document per code (de documentnaam is de code),
met het veld `used` (boolean) op `false`. Een code werkt één keer.

## Beperkingen die je moet kennen

- **Geen pushmeldingen.** Een medewerker ziet een nieuw bericht pas als de medewerker-app draait.
  Dat vraagt een server (Blaze) of een eigen dienst die op de achtergrond luistert.
- **Bijlagen in de chat zijn via een link voor iedereen toegankelijk.** Delen met één specifieke
  persoon vraagt hun e-mailadres, en dat hebben we in de chat niet. Daarom is de link publiek en
  vraagt de app eerst om bevestiging.
- **Uitnodigingscode is niet waterdicht.** De code wordt gecontroleerd nadat het account is
  aangemaakt. Echt afsluiten vraagt een server-functie (Blaze).
- **Leesrecht op `invites`.** De regels laten elke ingelogde gebruiker de hele lijst zien. Dat
  kan strakker met `allow get` in plaats van `allow read`. Nog niet aangepast.
- **Oudere gesprekken zonder deelcode.** Gesprekken die vóór versie 0.3.0 zijn gestart, hebben
  geen deelcode. De medewerker vult die dan zelf in.
- **Schermdeling is alleen met STUN.** Dat werkt op de meeste thuisnetwerken, maar niet achter
  alle firewalls. Dat is een bewuste keuze (gratis).
- **Chat en notities zijn niet eind-tot-eind versleuteld.**
- **Nog niet gebouwd:** typindicator, leesbevestiging, profielfoto's, bestandsvoorbeelden,
  downloadstatus en een Engelse interface.
- **Geen release-APK:** er is geen signing-configuratie.

## Lessen uit de Keybase-app

- Eind-tot-eind-versleuteling: de server mag de inhoud van berichten niet kunnen lezen.
  Dit moet nog gebouwd worden voor chat.
- Een melding of push wordt pas getoond als de juiste account actief is.
- Geen onnodige rechten of SDK's; alleen wat de app echt nodig heeft.
- Pushmeldingen lopen via Firebase, maar moeten door een eigen server verstuurd worden.
  Een eigen Firebase-project ontvangt geen berichten van andere servers.

## Bediening op afstand instellen (op het gedeelde toestel)

1. Instellingen → Toegankelijkheid → **ASK HELP DDA** → aanzetten.
2. Bij een gesideloade APK (niet uit de Play Store) blokkeert Android dit vaak. Dan eerst:
   Instellingen → Apps → ASK HELP DDA → ⋮ → **Beperkte instellingen toestaan**.
3. Daarna kan de ondersteuner bedienen, na toestemming op het toestel (de eerste keer).
4. Na een herinstallatie staat deze dienst weer uit en moet je hem opnieuw aanzetten.

## Besluiten voor schermdeling en bediening

- **Toestemming alleen de eerste keer:** het andere toestel moet bij de eerste verbinding
  met een persoon op "Toestaan" tikken. Daarna kan die persoon meteen verbinden.
- **Altijd zichtbaar:** zolang iemand meekijkt of bestuurt, staat er een melding op het
  scherm van het andere toestel. Die melding kan niet worden uitgezet.
- **Altijd een stop-knop:** het andere toestel kan de verbinding altijd met één knop stoppen.
- **Vertrouwen intrekken:** het andere toestel kan een persoon altijd weer laten vragen
  om toestemming.
- **Alleen de klant-app is host:** de medewerker-app heeft geen opnamerechten en geen
  toegankelijkheidsdienst. Ze kan alleen kijken en bedienen als de klant dat toestaat.

## Veiligheid van schermdeling

Schermdeling en besturing op afstand worden misbruikt door oplichters.
Daarom: de host geeft altijd eerst toestemming, de gebruiker ziet altijd een duidelijke
melding wanneer iemand meekijkt, en een sessie eindigt met een code die je zelf kiest.
Het veiligheidsscherm met de regels is het eerste onderdeel hiervan.

## Bouwen

```
./gradlew :core:testDebugUnitTest :app:assembleDebug :staff:assembleDebug
```

Vereist: JDK 17+ (we gebruiken JDK 25), Android SDK met platform 37 en build-tools 37.

`app/google-services.json` en `staff/google-services.json` staan niet in git. De medewerker-app
is in Firebase geregistreerd als `com.digitaldope.support.staff`, met dezelfde debug-SHA-1 als
de klant-app. `local.properties` staat ook niet in git.

De Firestore-regels (`firestore.rules`) publiceer je handmatig in de Firebase-console, onder
Firestore → Rules.
