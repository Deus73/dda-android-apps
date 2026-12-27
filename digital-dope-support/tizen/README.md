# ASK HELP DDA TV (Tizen)

Tv-versie van de klantapp voor Samsung-tv's uit **2020** (Tizen 5.5/6.0).

Release: <https://github.com/Deus73/digital-dope-support-downloads/releases/tag/tizen-v0.1.0>

Inloggen, gesprekken met support, chatten en berichten ontvangen. Bediening met
de pijltjes en OK-knop van de afstandsbediening; de terugknop gaat één scherm terug.

## Wat de tv-versie wel en niet doet

Wel:
- inloggen met hetzelfde account als de Android-app;
- eigen gesprekken en de status zien;
- een nieuw gesprek starten en tekstberichten sturen;
- gesprek sluiten of verwijderen met bevestiging;
- online-status van support zien (hartslag elke 60 seconden).

Niet:
- bestanden of foto's uploaden (geen camera en geen bestandskiezer op tv);
- schermdeling starten (dat is de rol van de telefoon/tablet);
- apps uit de catalogus installeren (Android-only);
- pushmeldingen; de app ververst elke 3 seconden zolang een gesprek open is.

## Bouwen

```sh
./tools/build-tizen.sh
```

Resultaat: `build/tizen/ASK-HELP-DDA-TV-0.1.0.wgt` plus een bronzip.
Het `.wgt` is een zip met `config.xml` in de root.

## Op een Samsung-tv installeren

Een Samsung-tv accepteert alleen een **ondertekend** `.wgt` met een
Samsung-distributiecertificaat. Het script levert daarom een ongetekend widget;
onderteken het met je eigen Samsung-account:

1. Installeer **Tizen Studio** met het *Samsung Certificate Extension* en
   *TV Extensions*.
2. Maak in Certificate Manager een **Samsung**-certificaat (auteur + distributeur)
   voor je tv.
3. Maak een profiel aan en onderteken:

   ```sh
   TIZEN_PROFILE=jouw-profiel ./tools/build-tizen.sh
   ```

   Of handmatig:

   ```sh
   tizen package -t wgt -s jouw-profiel -o build/tizen tizen/
   ```

4. Zet de tv in **Developer mode** (Apps → cijfertoetsen `12345` → Developer mode
   aan, IP van de tv invullen) en herstart de tv.
5. Verbind en installeer:

   ```sh
   sdb connect <tv-ip>:26101
   sdb install build/tizen/ASK-HELP-DDA-TV-0.1.0.wgt
   ```

Zonder Samsung-certificaat kun je het widget niet op een retail-tv installeren.
Voor ontwikkelen kan een Tizen-testcertificaat soms werken, maar dat is niet
gegarandeerd op een Samsung-toestel.

## Configuratie

- Firebase-project: `digital-dope-advisors-support`.
- De publieke Firebase API-key staat in `js/firebase.js`; dat is normaal voor
  client-apps. De Firestore-regels blijven de toegang bepalen.
- Geen service-account of geheim in de tv-app.

## Beperkingen van de browser

De app gebruikt geen Firebase SDK maar de REST-API, zodat hij werkt op de
Chromium-browser van Tizen 5.5/6.0. Daardoor:
- geen live Firestore-streams; verversen gebeurt met polling;
- bij een netwerkstoring blijft het laatste scherm staan en verschijnt een foutmelding;
- de app moet open blijven voor nieuwe berichten. Zet de tv niet onnodig in
  standby tijdens een gesprek.

## Testen

```sh
node --test test/core.test.cjs
```

De test dekt statuslabels, Firestore-conversie, document-id's, online-berekening,
sortering, tijdweergave en scrollgedrag. De UI is met de afstandsbediening te
testen op een tv of in de Tizen-emulator (TV 6.0).
