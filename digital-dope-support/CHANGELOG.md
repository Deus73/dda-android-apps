# Changelog

## ASK FOR HELP Windows 0.1.0 (proefversie)

- Windows-klantapp als Electron-shell rond dezelfde webapp als iOS, op dezelfde
  Firebase-backend. Naam op Windows: ASK FOR HELP, niet DDA SUPPORT.
- Chat, notities, Apps-links, profiel, registratie en accountverwijdering hergebruikt.
- Platformteksten en Apps-acties aangepast: downloaden/delen, geen APK- of
  Apple-profielinstallatie op Windows.
- Sandbox, contextisolatie, beperkte IPC, CSP en bevestiging vóór externe links.
  Aanmeldsessie alleen in het geheugen; geen opgeslagen wachtwoorden of tokens.
- Desktopfocus, Escape en dialoogfocusbegrenzing; licht/donker en NL/EN.
- Dubbele uitlogbevestiging toegevoegd aan de gedeelde webapp, ook voor iOS.
- Linux/Electron-bedieningstest met gesimuleerde Firebase-antwoorden geslaagd;
  Windows zelf en echte Storage-uploads nog niet gevalideerd.

## Klant-app 0.13.0 (18) en medewerker-app 0.8.0 (11)

- Apps-lijst vereenvoudigd: één focusbare rij per app opent een detailvenster
  met installeren/bijwerken, delen, browser, en voor support bewerken/verwijderen.
  Geen geneste knoppen meer in de rij, zodat D-pad en muis voorspelbaar werken.
- Duidelijke focusrand en hoverfeedback; de rij toont status (Installeren,
  Bijwerken, Geïnstalleerd, Profiel openen of downloadpercentage).
- Detailvenster toont pakketnaam, versiecode, grootte en nieuwere-versiemelding,
  met voortgang en annuleren tijdens een download.
- Geïnstalleerde versie wordt opnieuw gelezen na installatie en na
  **Updates controleren**. **Alles bijwerken** blijft beschikbaar.
- Core compileert; 29 core-tests slagen. Niet op een fysieke tv/afstandsbediening
  getest.

## ASK HELP DDA iOS 0.1.0 (bron)

- Nieuwe klantversie voor iPhone en iPad als WKWebView-shell rond de bestaande
  webapp. Geen tweede SwiftUI-implementatie van chat en notities.
- Inloggen, registreren met uitnodigingscode, chat, gesprek sluiten/verwijderen,
  notities, delen, profiel, foto, thema, taal en de Apps-tab.
- Native brug voor externe links, delen, kopiëren, haptiek, badge, statusbalk
  en app-instellingen. Toetsenbord verkleint de webview; veilige randen via
  `env(safe-area-inset-*)`.
- Firebase Auth, Firestore en Storage via REST. Storage-regels voor
  chatbijlagen (50 MB, alleen gespreksdeelnemers en support) en CORS-configuratie
  voor de `null`-oorsprong van WKWebView toegevoegd.
- Account verwijderen met dubbele bevestiging en wachtwoordcontrole; verwijdert
  gesprekken, berichten, bijlagen, notities, gedeelde-notitiedeelname, profiel,
  avatar, aanwezigheid, gebruikersdocument en deelcode.
- XcodeGen-project, app-iconen, Info.plist, Swift-shell en 16 Node-tests
  toegevoegd. De Swift-shell is op Linux niet gecompileerd; macOS/Xcode is nodig
  voor bouwen, ondertekenen en TestFlight. Zie `docs/ios.md`.

## ASK HELP DDA TV 0.1.0 (Tizen)

- Nieuwe tv-versie van de klant-app voor Samsung-tv's uit 2020 (Tizen 5.5/6.0).
- Inloggen met hetzelfde Firebase-account, eigen gesprekken en chat met support.
- Bediening met pijltjes en OK; terugknop gaat één scherm terug.
- Gesprek sluiten of verwijderen met bevestiging; uitloggen met bevestiging.
- Firebase Auth en Firestore via REST in plaats van de SDK, zodat de app op de
  oudere tv-browser werkt. Gesprekken worden elke 10 seconden ververst, berichten
  elke 3 seconden zolang een gesprek open is.
- Geen bestandsupload, camera of schermdeling op tv.
- 10 Node-tests geslaagd; inloggen, chat, antwoord ontvangen, sluiten,
  verwijderen en uitloggen end-to-end getest in Chromium tegen Firebase.
- Installatie op een fysieke Samsung-tv en Samsung-certificaat nog niet getest;
  het meegeleverde `.wgt` is ongetekend. Zie `docs/tizen.md`.

## Klant-app 0.12.0 (17) en medewerker-app 0.7.0 (10)

- Compacte Apps-lijst met app-iconen, bestandsgrootte, installatieknop en optiemenu.
- Installeren haalt de APK op en opent Android's installatiebevestiging, inclusief
  toestemming voor onbekende bronnen. Downloadvoortgang en annuleren beschikbaar.
- Updates controleren vergelijkt pakket- en versiegegevens met geïnstalleerde apps.
  Alles bijwerken biedt updates achter elkaar aan; de eigen app komt als laatste.
- Alleen de nieuwste catalogusversie per pakket wordt getoond. Oudere vermeldingen
  blijven bewaard, maar zijn niet dubbel zichtbaar.
- Support: compacte gebruikerslijst en direct gebruiker aanmaken met naam/e-mail.
  De klant ontvangt een wachtwoordmail; support blijft ingelogd.
- Achtergrondmodus met berichtmeldingen, stopknop en automatisch starten na boot.
  Schakelaar en batterij-instellingen staan in Profiel. Android/OEM-beperkingen en
  geforceerd stoppen kunnen autostart onderbreken.
- Geen Tickets-tab meer in ASK HELP DDA. Gesprekken staan onder Home.
- R8/resource-shrinking en compressie van native bibliotheken: circa 21,5 MiB per
  universele APK, ruim 55% kleiner; ARM32, ARM64 en x86_64 blijven ondersteund.
- 29 core-tests geslaagd; rechtstreeks installeren van Termux, aanmaken van een
  tijdelijke klant en achtergrondstart na Android-herstart getest op emulator.


## Klant-app 0.11.0 (versiecode 16) en medewerker-app 0.6.0 (versiecode 9)

- Nieuwe tab **Apps** in beide apps, met één gedeelde catalogus.
- Support kan APK's en Apple `.mobileconfig`-profielen toevoegen, bewerken en
  verwijderen. Toevoegen via HTTPS-link of bestandsupload naar Google Drive
  (maximaal 512 MB, gedeeld met iedereen met de link).
- Klanten kunnen downloadlinks openen of delen. APK-installatie verloopt via de
  browser en Android; Apple-profielen moeten op een Apple-apparaat worden geopend.
- Medewerker-app bevat nu ook uitnodigingscodes en vervangende klantdeelcodes
  onder **Gebruikers → Codes maken**.
- 25 core-tests en 9 catalogus-autorisatiecontroles geslaagd. Catalogusbeheer,
  klantweergave, delen, browseroverdracht, bestandskeuze en Drive-annulering getest
  op emulator-5560. Volledige Drive-upload en Apple-installatie nog niet bevestigd.
- Gebruik en testdetails: [Apps-catalogus](docs/apps-catalog.md).

## Klant-app 0.10.0 (`com.digitaldope.support`, versiecode 15)

### Nieuw
- Foto's en video's maken en versturen in de chat: bijlageknop, dan "Foto maken" of "Video opnemen". De opname gaat door dezelfde bevestiging en Google Drive-link als een bestand. Video's zijn beperkt tot 3 minuten en 45 MB.
- Instellingen en toestemmingen compleet: updates installeren, Termux-commando's, batterij, camera, Google Drive en schermdeling, met de huidige status en een knop waar dat nodig is.
- Versie en ontwikkelaarsopties staan nu in de instellingen.
- Termux-opdrachten van support: datum, geheugen en processor (alleen-lezen, met jouw toestemming).

### Gewijzigd
- Profiel compacter: e-mail, WhatsApp, naam en geboortedatum staan boven de deelcode. Foto kiezen en verwijderen zit in het menu van de profielfoto. Weergave staat op één regel.

### Testen
- Opname van een foto en een video in de chat, met bevestiging, annuleren en opruimen van de cache. Drive-upload niet getest op de emulator (geen Google-account).
- Termux-opdracht processor: aanvraag, toestemming en resultaat ("2") getest.
- Update van 0.9.0 naar 0.10.0 via de knop in het profiel.

## Medewerker-app 0.5.0 (`com.digitaldope.support.staff`, versiecode 8)

De app heet nu DDA SUPPORT.

### Nieuw
- Termux-commando's: een aparte bibliotheek met de 317 commando's uit de handleiding. Zoeken en categorieën, en per commando: kopiëren, in Termux zetten, of (alleen-lezen) aan de klant vragen.
- Termux zetten betekent: het commando verschijnt in de prompt van Termux en wordt niet uitgevoerd. Je drukt zelf op Enter.
- Vanuit een gesprek open je alle commando's, met de klant erbij.

### Testen
- Zoeken, "In Termux" (het commando verschijnt in de prompt), en de aanvraag voor processor met resultaat getest. De kopieerknop is niet apart op het toestel getest.
- Update van 0.4.0 naar 0.5.0 via de knop in het profiel.

## Klant-app 0.9.0 (`com.digitaldope.support`, versiecode 14)

De app heet nu ASK HELP DDA.

### Nieuw
- Gesprek verwijderen: een prullenbak in het gesprek, met bevestiging. Het gesprek en alle berichten verdwijnen voor jou én voor support.

### Gewijzigd
- Vaste avatars zijn verwijderd. Een eigen foto kan nog steeds.
- Naam: ASK HELP DDA (was SUPPORT DDA).

### Testen
- Gesprek verwijderen door de klant, met bevestiging. Getest op emulator.
- Update van 0.8.3 naar 0.9.0 via de knop in het profiel. Getest op emulator.

## Medewerker-app 0.4.0 (`com.digitaldope.support.staff`, versiecode 7)

De app heet nu DDA SUPPORT.

### Nieuw
- Gebruikers: een lijst met alle klanten en medewerkers, met naam, e-mail en online-status. Online staat bovenaan; het filter "Online" toont alleen wie er nu is.
- Chatten vanuit de lijst: het bestaande open gesprek wordt hergebruikt. Anders start er een gesprek dat op antwoord van de klant wacht.
- Helpen vanuit de lijst: opent het schermdelingsscherm met de deelcode van die klant. Deelcode invoeren blijft beschikbaar.
- Gesprek verwijderen, met bevestiging, voor jou én voor de klant.

### Gewijzigd
- Het tabblad "Scherm" is vervangen door "Gebruikers".
- Naam: DDA SUPPORT (was DDA Medewerkers).

### Testen
- Gebruikerslijst, filter Online, Chatten (nieuw en hergebruikt), Helpen en gesprek verwijderen. Getest op emulator.
- Update naar 0.4.0 via de knop in het profiel. Getest op emulator.

### Bekend
- Medewerkers zien de namen en e-mailadressen van alle klanten. Dat is nodig voor de gebruikerslijst.

## Medewerker-app 0.1.0 (`com.digitaldope.support.staff`, versiecode 1)

### Nieuw
- Eigen app voor supportmedewerkers, met dezelfde backend als de klant-app.
- Inloggen zonder registratie. Een account zonder supportvlag krijgt "Geen toegang".
- Wachtrij met de filters "Te doen", "Alle open" en "Gesloten". Gesprekken die op support wachten staan bovenaan.
- Gesprek met klantgegevens en bedieningsknoppen: oppakken, vrijgeven, wacht op klant, sluiten en heropenen.
- Scherm van de klant bekijken, met de deelcode van het gesprek al ingevuld.
- Notities, bestanden en profiel met thema-keuze.
- Aanwezigheidssignaal, zodat klanten zien dat support online is.

### Testen
- Gesprek: oppakken, antwoorden, wacht op klant, vrijgeven, sluiten en heropenen. Getest gsm ↔ emulator.
- Live beeld van het scherm van de klant: getest.
- Bedienen op afstand: niet opnieuw getest in deze versie.

### Bekend
- Geen meldingen bij nieuwe berichten: de app moet open zijn.

## Medewerker-app 0.3.1 (`com.digitaldope.support.staff`, versiecode 6)

### Gewijzigd
- Opdrachten: de lijst met Termux-opdrachten is nagekeken. Alleen-lezen, vaste opdrachten.

## Klant-app 0.8.3 (`com.digitaldope.support`, versiecode 13)

### Gewijzigd
- Termux-opdrachten van support: het resultaat komt nu terug in het verzoek. Een geslaagde opdracht wordt ook als geslaagd getoond.

### Testen
- Opdracht "uptime": melding, Toestaan, resultaat in het verzoek en status "done". Getest op emulator.

## Klant-app 0.8.2 (`com.digitaldope.support`, versiecode 12)

### Nieuw
- Termux-commando's: een rij knoppen boven het toetsenbord met de meest gebruikte commando's (ls, cd, pkg, df, ps, ping, curl en meer). Een tik zet het commando in de prompt, zonder dat het wordt uitgevoerd. Lang indrukken toont een tweede commando.
- Installeren via het profiel: kopieert het installatiescript naar het klembord. Plak het in Termux en druk op Enter.

## Klant-app 0.8.1 (`com.digitaldope.support`, versiecode 11)

### Gewijzigd
- Gegevens aanpassen: het venster heeft nu één titel.

## Medewerker-app 0.3.0 (`com.digitaldope.support.staff`, versiecode 5)

### Nieuw
- Termux-opdracht vanuit het gesprek: vraag een vaste, alleen-lezen opdracht aan (systeeminfo, opslag of bedrijfstijd). De klant moet die eerst toestaan.
- Profiel met dezelfde gegevens en vaste avatars als de klant-app.

## Klant-app 0.8.0 (`com.digitaldope.support`, versiecode 10)

### Nieuw
- Termux-opdrachten op verzoek van support. Je ziet eerst een melding met de opdracht en kiest zelf Toestaan of Weigeren. Opdrachten zijn alleen-lezen.
- Termux openen vanuit het profiel, of ophalen bij F-Droid als het nog niet is geïnstalleerd.
- Gegevens aanpassen via een knop in het profiel, in plaats van een formulier op de pagina.

## Medewerker-app 0.2.1 (`com.digitaldope.support.staff`, versiecode 4)

### Nieuw
- Klembord: "Plakken" in de invoervelden voor de deelcode en de uitnodigingscode, en "Kopieer" bij je deelcode. Werkt ook met de afstandsbediening op TV.

## Klant-app 0.7.1 (`com.digitaldope.support`, versiecode 9)

### Nieuw
- Klembord: "Plakken" in de invoervelden voor e-mail, wachtwoord, uitnodigingscode en deelcode, en "Kopieer" bij je deelcode. Werkt ook met de afstandsbediening op TV.

## Medewerker-app 0.2.0 (`com.digitaldope.support.staff`, versiecode 3)

### Nieuw
- Android TV: de app staat in het TV-startscherm, met een eigen banner.
- Profiel met dezelfde gegevens en vaste avatars als de klant-app.
- Dubbele bevestiging voor uitloggen.
- Eigen app-icoon in cyaan, en de naam DDA Medewerkers.

### Gewijzigd
- Schermen zijn compacter, en de gekozen keuze (chips en onderbalk) is duidelijker.
- Updates: de APK komt van GitHub.

## Klant-app 0.7.0 (`com.digitaldope.support`, versiecode 8)

### Nieuw
- Mijn gegevens: voornaam, achternaam, geboortedatum, adres, WhatsApp-nummer en e-mailadres. Alleen jij ziet deze gegevens.
- Vaste avatars: kies een van de acht vaste avatars als je geen foto wilt.
- Dubbele bevestiging voor uitloggen.
- Nieuw app-icoon: paarse chatbel met DDA.

### Gewijzigd
- Schermen zijn compacter, en de gekozen keuze (chips en onderbalk) is duidelijker.
- Updates: de APK komt van GitHub.

## Klant-app 0.6.0 (`com.digitaldope.support`, versiecode 7)

### Nieuw
- Profielfoto: kies een foto in je profiel. De foto wordt bijgesneden tot een vierkant en klein opgeslagen. Je kunt hem ook verwijderen.
- Ontwikkelaarsopties openen vanuit het profiel. Staan ze uit, dan legt de app uit hoe je ze aanzet.

### Gewijzigd
- Updates: de gedownloade APK wordt eerst gecontroleerd op app en versienummer, voordat het installatiescherm opent.
- Updates: als de toestemming om apps te installeren ontbreekt, opent "Installeren" nu de instelling.

## Klant-app 0.5.0 (`com.digitaldope.support`, versiecode 6)

### Nieuw
- Android TV: dezelfde app als op de telefoon, te vinden in het TV-startscherm met een eigen banner.
- Op TV bedien je alles met de afstandsbediening. De focus is zichtbaar aan de kaarten en knoppen.
- Op TV is de tekst groter en is er meer marge aan de randen.

### Gewijzigd
- Op TV zijn het schermdelen en de bediening op afstand uitgeschakeld, omdat een TV niet als telefoon gedeeld kan worden.

## Medewerker-app 0.1.1 (`com.digitaldope.support.staff`, versiecode 2)

### Nieuw
- Eigen inlogscherm met de badge MEDEWERKERS en het icoon met het cyaan kader en het label SUPPORT.
- Uitloggen vraagt eerst om bevestiging.

## Klant-app 0.4.1 (`com.digitaldope.support`, versiecode 5)

### Nieuw
- Nieuw app-icoon: een chatbel met DDA, zodat de klantapp en de medewerkerapp duidelijk van elkaar te onderscheiden zijn.
- Uitloggen vraagt eerst om bevestiging, zodat een per ongeluk aangeraakte knop je niet uitlogt.
- Bij Toegankelijkheid instellen staat nu uitleg voor toestellen die de schakelaar blokkeren: via App-info → ⋮ → Beperkte instellingen toestaan.

## Klant-app 0.4.0 (`com.digitaldope.support`, versiecode 4)

### Nieuw
- Engelse taal: kies onder Instellingen → Taal tussen Nederlands en English. De keuze blijft bewaard na een herstart.
- Alle teksten in de klantapp zijn vertaald, inclusief statussen, meldingen en de veiligheidsregels.

### Gewijzigd
- De app heet nu SUPPORT DDA.

## Klant-app 0.3.0 (`com.digitaldope.support`, versiecode 3)

### Nieuw
- "Scherm delen met support": uitleg, status van het toestel en de eigen deelcode.
- Nieuwe gesprekken krijgen de deelcode van de klant mee, zodat support niet hoeft te vragen.

### Gewijzigd
- Code verdeeld over drie modules: `core` (gedeeld), `app` (klant) en `staff` (medewerker).
- "Scherm delen" is geen kijkscherm meer. Het bekijken van andermans scherm zit alleen in de medewerker-app.
- Firestore-regels voor tickets strakker: een klant wijzigt alleen status, laatste bericht en tijd.
  Een medewerker kan daarnaast de toewijzing zetten, alleen aan zichzelf of om los te laten.
- Veiligheidsregels: de tekst begint nu onder de statusbalk, en de hele regel is aan te tikken.
- Inlogscherm en registratie: begint nu onder de statusbalk.
- Scherm bekijken: de terugknop heet "Terug".

### Opgelost
- Tekst overlapte de statusbalk op het veiligheids- en inlogscherm.

## Klant-app 0.2.0 (versiecode 2)

### Nieuw
- Chat met support: tickets, tekstberichten (live), status per ticket, bijlagen via Google Drive
  (na bevestiging), melding bij verbindingsverlies, gesprek sluiten.
- Startpagina met vier grote knoppen (Chat starten, Scherm delen, Bestand sturen, Notities)
  en de drie laatste tickets.
- Supportstatus (online of offline) uit echte aanwezigheidsgegevens; geen verzonnde medewerkers.
- Ticketoverzicht en onderbalk: Home, Tickets, Notities, Profiel.
- Profielpagina met thema-keuze: donker (standaard), licht of systeem.
- Notities: zoeken, automatisch bewaren, koppeling aan een ticket, verwijderen met bevestiging.
- Splashscreen en nieuw appicoon (het logo op een donkere achtergrond).

### Gewijzigd
- Ontwerp in de merkkleuren (achtergrond #0C111C, kaarten #192233, primair #8C5CFF,
  accent #2DE2E6, online #22C55E, fout #EF4444), afgeronde kaarten, raster van 8 dp.
- Accentkleuren volgen het thema, zodat het lichte thema leesbaar blijft.
- Bestandenscherm: uploadvoortgang, grootte en datum, openen, deellink, delen per e-mail.
- Firestore-regels: aanwezigheid (`presence`), tickets en berichten.
- Het logo staat op het inlogscherm en het registratiescherm.

### Opgelost
- Supportstatus sprong direct na het starten naar "offline". Het serverstempel was nog niet
  bevestigd, en de klokvergelijking was te streng.
- Bij een verzendfout ging de tekst van het bericht verloren; die blijft nu staan.
- Support zag "Wacht op jouw antwoord"; support krijgt nu een eigen label.
- Lichte thema: het cyaan was te zwak op de lichte achtergrond. De accentkleuren volgen nu het thema.
- Profielpictogram: een hoofd met schouders in plaats van een trap.

### Bekend
- Geen pushmeldingen, typindicator, leesbevestiging of profielfoto's; namen zijn "Klant" en "Support".
- Bijlagen in de chat zijn via een publieke link te openen.
- Chatberichten zijn niet eind-tot-eind versleuteld.
- De melding bij verbindingsverlies is niet met een echte offline-situatie getest.

## Niet in een versie

- Release-APK: nog niet gebouwd, omdat er geen signing-configuratie is.
- Splashscreen en appicoon van de medewerker-app: dezelfde afbeelding als de klant-app, met een andere naam.
