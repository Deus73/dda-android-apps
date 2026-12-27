# Installatie

## Eisen

- WordPress 6.0 of nieuwer
- PHP 8.0 of nieuwer
- WooCommerce actief

## Installeren

1. Maak een back-up van de database en van `wp-content/plugins`.
2. Ga in WordPress naar **Plugins > Nieuwe plugin > Plugin uploaden**.
3. Upload `dda-mobiele-winkel-1.3.0.zip` en activeer de plugin.
4. Ga naar **WooCommerce > Mobiele winkel**.
5. Stel media, maten, merken en teksten in. Het voorbeeld rechts beweegt mee.
6. Sla op.
7. Plaats `[mobiele_winkel]` op een pagina, in een kortcodeblok of in een paginablok.

## Shortcode

```
[mobiele_winkel]
```

Per pagina af te wijken:

```
[mobiele_winkel categorie="kweeklampen" aantal="4" bron="sale" titel="Aanbiedingen"]
```

| Attribuut | Waarden | Betekenis |
|---|---|---|
| `categorie` | categorie-slug | Producten uit één categorie |
| `aantal` | 1 tot 24 | Aantal producten |
| `bron` | `new`, `sale`, `featured`, `category` | Productselectie |
| `titel` | tekst | Toegankelijke paginakop van de module |
| `klasse` | css-klasse | Extra klasse op de module |
| `alleen_mobiel` | `1` of `0` | Toont op desktop een melding in plaats van de winkel |

De attributen overschrijven alleen de weergave op die pagina. De opgeslagen instellingen blijven leidend voor de rest.

Met `alleen_mobiel="1"` is de pagina alleen voor mobiele apparaten. Desktopbezoekers zien een korte melding op de pagina zelf; ingelogde beheerders kunnen de module op desktop blijven bekijken. De pagina blijft zelfstandig en de webshop of het thema wordt niet aangepast.

## Wat de module toont

- Mededeling bovenaan, optioneel met link.
- Koptekst met logo, zoeken en winkelwagen.
- Hero met afbeelding of video (nooit automatisch spelend) en tekst.
- Merkenstrook met eigen logo's.
- Categorietegels met de categorieafbeelding uit WooCommerce.
- Productraster met echte prijzen, voorraad en koopknop.
- Vaste winkelwagenbalk met aantal en subtotaal.
- Voettekst met winkelgegevens.

## Controle na installatie

1. Open de pagina met de shortcode op een telefoonbreedte van 360 px en 430 px.
2. Controleer of er geen horizontale schuifbalk is.
3. Open zoeken met Tab en Enter. Typ minimaal twee letters. Sluit met Escape.
4. Voeg een product toe en controleer of het aantal in de winkelwagen bijwerkt.
5. Open een product en keer terug.
6. Zet in het beheer "Verberg boven 782 px" aan en controleer de desktopweergave.
7. Zet `alleen_mobiel="1"` op de shortcode en controleer of een desktopbezoeker een mobiel-melding ziet in plaats van de winkel.
8. Zet de systeeminstelling "beweging verminderen" aan en controleer of overgangen stoppen.
9. Kies een te lichte tekstkleur en sla op. De tekst moet terugvallen op de geteste donkere kleur.

## Rollback

1. Deactiveer de plugin. De shortcode verdwijnt; er blijft geen lege sectie achter.
2. Verwijder de pluginmap.
3. De instellingen staan in de optie `mw_settings`. Verwijder die alleen als je zeker weet dat je ze niet meer nodig hebt.

De plugin wijzigt geen themabestanden, geen WooCommerce-templates en geen bestellingen.
