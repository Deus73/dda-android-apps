# Ontwerp: DDA Mobiele Winkel

Richting: aansluiten op de bestaande winkeltaal van Growshop Sluis, met een donkere kop en een lichte verkooplaag. De module moet in elk thema staan zonder de omgeving over te nemen.

Reading this as: een mobiele winkelmodule voor een WooCommerce-shop, in een rustige donker-groene winkeltaal, dial ENERGY 2 / RHYTHM 2 / MOTION 1.

## Dials

- **ENERGY 2:** één groene handelingskleur en een donkere kop geven richting, zonder schreeuwerige badges of glow.
- **RHYTHM 2:** hero, merken, categorieën en producten hebben verschillende composities. Binnen het productraster is het ritme bewust gelijk, omdat vergelijken daar de taak is.
- **MOTION 1:** alleen korte hover- en openingsstanden. Geen scrollreclame, parallax of automatisch spelende video.

## Beslissingen met reden (R-31)

- **Donkere kop, lichte kaarten:** de kop draagt de merknaam en navigatie, de kaarten dragen prijs en productinformatie. Zo blijft tekst op de plek waar hij wordt gelezen het best leesbaar.
- **Groen als enige actiekleur:** dezelfde kleur als de winkelaccenten. Knoppen, de winkelwagencirkel en de mededeling gebruiken hem; randen en prijzen blijven neutraal.
- **Systeemletters (Arial/Helvetica):** sluiten aan op het bestaande winkellogo en vragen geen extra fontverzoek op mobiel.
- **Hoekradius als instelling:** de standaard is 6 px, strak genoeg voor een winkel en zacht genoeg voor kaarten. De beheerder kan naar 0 of 28 px.
- **Productfoto's in een vaste verhouding:** het raster blijft uitgelijnd ook als leveranciersfoto's verschillen. De beheerder kiest vierkant, 4:5, 3:4 of 16:9.
- **Merken in originele kleur:** logo's zijn herkenning, geen decoratie. Geen filter of grijstint die het merk onleesbaar maakt.
- **Eén vastgezette winkelwagenbalk:** op een mobiele winkel is de winkelwagen de belangrijkste vervolgstap. De balk verschijnt alleen als de beheerder hem aanzet, volgt de breedte van de module en verdwijnt als de module uit beeld is. Zonder JavaScript blijft de winkelwagen in de koptekst staan; de vaste balk verschijnt dan niet.
- **Zoeken als uitklapbaar paneel:** bespaart hoogte in de kop. Het formulier werkt zonder JavaScript; live resultaten zijn een aanvulling, geen voorwaarde.
- **Geen eigen producten of prijzen:** de module leest WooCommerce. Lege selecties tonen een eerlijke melding met een link naar de winkel.
- **Media zijn optioneel:** zonder logo gebruikt de module het site-logo, zonder hero blijft de tekst staan, zonder merken verdwijnt de strook. Geen lege kaders of verzonnen beelden.
- **Contrastcontrole bij opslaan:** een te licht tekstpaar wordt teruggezet naar de geteste standaard. Kleurvrijheid mag de leesbaarheid niet breken.
- **Vaste tapdoelen:** elke knop en elk menu-item is minimaal 44 px hoog, ook als de knophoogte lager wordt gezet.
- **Focusring in accentkleur:** zichtbaar op zowel de donkere kop als de lichte kaarten.
- **Reduced motion:** de instelling staat standaard aan, maar het systeem wint altijd.

## Opzettelijk weggelaten

- Geen testimonials, statistieken of keurmerken.
- Geen nepkortingen of verzonnen voorraad.
- Geen automatisch spelende video.
- Geen eigen checkout of betaalstroom.
- Geen overrides van WooCommerce-templates.
- Geen aanname dat elke winkel hetzelfde thema gebruikt: alle css is gescoped op `.mw-shop`.
