=== DDA Mobiele Winkel ===
Contributors: deusdust
Tags: woocommerce, mobile, shop, storefront, brands
Requires at least: 6.0
Tested up to: 6.7
Requires PHP: 8.0
Stable tag: 1.3.0
License: GPLv2 or later
License URI: https://www.gnu.org/licenses/gpl-2.0.html

DDA mobiele webwinkel-plugin voor WordPress/WooCommerce: een instelbare mobiele shop-weergave met telefoonvoorbeeld, media, maten, categorieën, producten en merkelogo's.

== Description ==

DDA Mobiele Winkel zet een compacte winkelmodule op een pagina. De module gebruikt de echte producten, categorieën, prijzen en winkelwagen van WooCommerce. Alle vormgeving staat in één beheerpagina met een telefoonvoorbeeld dat direct meebeweegt.

De module is bedoeld voor winkels die op mobiel een rustige, overzichtelijke winkel willen zonder het hele thema om te bouwen. Op desktop kan de module verborgen blijven, zodat het thema daar de gewone winkel toont.

= Instellingen =

* Breedte: telefoonbreedte of volle breedte, met instelbare maximumbreedte.
* Raster: 1 tot 3 productkolommen, tussenruimte, hoekradius en sectieruimte.
* Maten: basistekst, koppen, prijs, kopteksthoogte, logo, knoppen en merkelogo's.
* Media: logo, hero-afbeelding, hero-video en videoposter uit de mediabibliotheek.
* Teksten: winkelnaam, ondertitel, mededeling, hero-tekst, knoplabel en voettekst.
* Merken: eigen logo's met naam en optionele link, in vrije volgorde.
* Categorieën: eigen selectie en volgorde van productcategorieën.
* Producten: nieuwste, aanbiedingen, aanbevolen of één categorie, met eigen aantal.
* Kleuren: achtergrond, kaarten, tekst, gedempte tekst, randen, accent en koptekst.
* Zichtbaarheid: mededeling, hero, zoeken, merken, categorieën, producten, voettekst en winkelwagenbalk.

= Kortcodes =

`[mobiele_winkel]` toont de module met de opgeslagen instellingen.

Optioneel per pagina:

* `[mobiele_winkel categorie="kweeklampen"]`
* `[mobiele_winkel aantal="4"]`
* `[mobiele_winkel bron="sale"]`
* `[mobiele_winkel titel="Aanbiedingen"]`
* `[mobiele_winkel alleen_mobiel="1"]`

Met `alleen_mobiel="1"` blijft de pagina een eigen pagina: op desktop staat een korte melding in plaats van de winkel. Ingelogde beheerders kunnen de module op desktop blijven bekijken. De webshop en het thema worden niet aangepast.

= Toegankelijkheid =

* Alle knoppen en links hebben een echte bestemming.
* Zoeken werkt zonder JavaScript via het formulier en met JavaScript via live resultaten.
* Het zoekpaneel opent met het toetsenbord en sluit met Escape.
* Focus is altijd zichtbaar.
* Elke klikbare knop is minimaal 44 px hoog.
* Reduced motion wordt gerespecteerd.
* Tekstcontrast wordt bij opslaan gecontroleerd; een te licht paar valt terug op de geteste standaard.

== Installation ==

1. Upload de map `mobiele-winkel` naar `/wp-content/plugins/`, of installeer de zip via Plugins > Nieuwe plugin > Plugin uploaden.
2. Activeer de plugin.
3. Ga naar WooCommerce > Mobiele winkel.
4. Kies media, maten en teksten en sla op.
5. Plaats `[mobiele_winkel]` op een pagina of in een paginablok.

WooCommerce moet actief zijn. Zonder WooCommerce toont de module een nette melding in plaats van producten.

== Frequently Asked Questions ==

= Verandert de plugin mijn thema? =

Nee. De plugin voegt alleen de module toe op de plek van de shortcode. De css is volledig gescoped op de module.

= Kan ik de module op desktop verbergen? =

Ja. Zet "Verberg boven 782 px" aan. Het thema toont dan op desktop de gewone winkel.

= Werken de producten en de winkelwagen echt? =

Ja. Producten, prijzen, voorraad, categorieën en de winkelwagen komen uit WooCommerce. De plugin maakt geen eigen producten of prijzen aan.

= Wat gebeurt er met een te laag contrast? =

Bij opslaan wordt het contrast van tekst op kaarten en van koptekst op de donkere balk gecontroleerd. Onder 4,5:1 valt de tekstkleur terug op de geteste standaard, zodat de winkel leesbaar blijft.

== Changelog ==

= 1.2.1 =
* Desktopbezoekers van een `alleen_mobiel`-pagina krijgen een melding op die pagina in plaats van een redirect naar de webshop.
* De pagina blijft een zelfstandige pagina; de webshop en het thema blijven ongewijzigd.

= 1.2.0 =
* Shortcode-attribuut `alleen_mobiel="1"` voor pagina's die alleen op mobiel de winkel tonen.
* Beheerders kunnen de pagina op desktop blijven bekijken.

= 1.1.0 =
* Unieke ID's per module, zodat meerdere shortcodes op één pagina geldige HTML geven.
* `categorie` selecteert nu ook zonder `bron="category"` de opgegeven categorie.
* Winkelwagenbalk reserveert alleen ruimte als hij zichtbaar is.
* Winkelwagentotaal verdwijnt na het leeghalen van de winkelwagen.
* Zoekveld en statusregel verwerken snelle opeenvolgende zoekopdrachten correct.

= 1.0.0 =
* Eerste versie: mobiele winkelmodule met telefoonvoorbeeld, media, maten, merken, categorieën, producten, kleuren en zichtbaarheidsinstellingen.
