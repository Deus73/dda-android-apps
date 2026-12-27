<?php
/**
 * Plugin Name:       DDA Mobiele Winkel
 * Description:       DDA mobiele webwinkel (WordPress/WooCommerce plugin) met instelbare mobiele shop-weergave, media, categorieën, producten en merken.
 * Version:           1.3.0
 * Requires at least: 6.0
 * Requires PHP:      8.0
 * Requires Plugins:  woocommerce
 * Author:            Deus Dust
 * License:            GPL-2.0-or-later
 * License URI:        https://www.gnu.org/licenses/gpl-2.0.html
 * Text Domain:       mobiele-winkel
 *
 * @package MobieleWinkel
 */

defined( 'ABSPATH' ) || exit;

define( 'MW_VERSION', '1.3.0' );
define( 'MW_FILE', __FILE__ );
define( 'MW_DIR', plugin_dir_path( __FILE__ ) );
define( 'MW_URL', plugin_dir_url( __FILE__ ) );

require_once MW_DIR . 'includes/settings.php';
require_once MW_DIR . 'includes/render.php';

if ( is_admin() ) {
	require_once MW_DIR . 'includes/admin.php';
}

/**
 * Standaardinstellingen. Elke waarde is een geldige beginstand zonder
 * verplichte media, zodat de module ook vers installeert meteen werkt.
 *
 * @return array
 */
function mw_defaults() {
	return array(
		// Algemeen.
		'enabled'            => 1,
		'width_mode'         => 'phone',
		'max_width'          => 430,
		'hide_desktop'       => 0,
		// Raster en maten.
		'columns'            => 2,
		'gap'                => 12,
		'radius'             => 6,
		'section_space'      => 20,
		'font_base'          => 15,
		'font_heading'       => 22,
		'font_price'         => 16,
		'header_height'      => 60,
		'logo_size'          => 40,
		'button_height'      => 44,
		'brand_height'       => 28,
		'brand_gap'          => 14,
		'brand_columns'      => 3,
		'image_ratio'        => '1-1',
		// Media.
		'logo_id'            => 0,
		'hero_id'            => 0,
		'hero_video_id'      => 0,
		'hero_poster_id'     => 0,
		// Teksten.
		'shop_title'         => 'Growshop Sluis',
		'tagline'            => 'Kweekbenodigdheden uit Sluis',
		'announcement'       => 'Gratis ophalen in de winkel',
		'announcement_url'   => '',
		'hero_title'         => 'Alles voor je kweek',
		'hero_text'          => 'Van lamp tot voeding. Bekijk het assortiment en haal je spullen op in de winkel.',
		'hero_cta_label'     => 'Bekijk het assortiment',
		'hero_cta_url'       => '',
		'footer_text'        => 'De Heksenketel en Growshop Sluis, Plompe Toren 5, Sluis.',
		// Merken.
		'brands'             => array(),
		'show_brands'        => 1,
		'brands_title'       => 'Merken in de winkel',
		// Categorieën.
		'categories'         => array(),
		'show_categories'    => 1,
		'category_columns'   => 2,
		// Producten.
		'product_source'     => 'new',
		'product_category'   => '',
		'product_count'      => 6,
		'show_products'      => 1,
		'show_add_to_cart'   => 1,
		'show_stock'         => 1,
		// Kleuren.
		'color_bg'           => '#f6f5f1',
		'color_surface'      => '#ffffff',
		'color_text'         => '#171a17',
		'color_muted'        => '#5c635d',
		'color_border'       => '#ddddd6',
		'color_accent'       => '#2f6b4f',
		'color_header'       => '#121614',
		'color_header_text'  => '#f6f5f1',
		// Gedrag.
		'show_announcement'  => 1,
		'show_hero'          => 1,
		'show_footer'        => 1,
		'show_sticky_cart'   => 1,
		'show_search'        => 1,
		'motion'             => 1,
	);
}

/**
 * Opgeslagen instellingen, aangevuld met de standaardwaarden.
 *
 * @return array
 */
function mw_options() {
	$saved = get_option( 'mw_settings', array() );
	if ( ! is_array( $saved ) ) {
		$saved = array();
	}
	$options = wp_parse_args( $saved, mw_defaults() );
	$options['brands']     = is_array( $options['brands'] ) ? $options['brands'] : array();
	$options['categories'] = is_array( $options['categories'] ) ? $options['categories'] : array();
	return $options;
}

/**
 * Leest een shortcodewaarde als ja/nee.
 *
 * @param mixed $value Invoer.
 * @return bool
 */
function mw_truthy( $value ) {
	return in_array( strtolower( (string) $value ), array( '1', 'true', 'ja', 'yes', 'on' ), true );
}

/**
 * Beeldverhoudingen als CSS-waarde.
 *
 * @return array
 */
function mw_image_ratios() {
	return array(
		'1-1'  => '1 / 1',
		'4-5'  => '4 / 5',
		'3-4'  => '3 / 4',
		'16-9' => '16 / 9',
	);
}

/**
 * Bronnen voor de productselectie.
 *
 * @return array
 */
function mw_product_sources() {
	return array(
		'new'      => 'Nieuwste producten',
		'sale'     => 'Aanbiedingen',
		'featured' => 'Aanbevolen producten',
		'category' => 'Eén categorie',
	);
}

/**
 * Geldige categorieën uit de winkel, in de gekozen volgorde.
 *
 * @param array $slugs Gekozen slugs.
 * @return WP_Term[]
 */
function mw_selected_categories( $slugs ) {
	if ( ! taxonomy_exists( 'product_cat' ) || empty( $slugs ) ) {
		return array();
	}
	$terms = array();
	foreach ( (array) $slugs as $slug ) {
		$term = get_term_by( 'slug', sanitize_title( $slug ), 'product_cat' );
		if ( $term && ! is_wp_error( $term ) ) {
			$terms[] = $term;
		}
	}
	return $terms;
}

/**
 * Merken als schone rijen: alleen een geldig beeld, naam of link.
 *
 * @param array $rows Opgeslagen rijen.
 * @return array
 */
function mw_brand_rows( $rows ) {
	$clean = array();
	foreach ( (array) $rows as $row ) {
		if ( ! is_array( $row ) ) {
			continue;
		}
		$image = absint( $row['image'] ?? 0 );
		$name  = sanitize_text_field( $row['name'] ?? '' );
		$url   = esc_url_raw( $row['url'] ?? '' );
		if ( $image && 'image' !== substr( (string) get_post_mime_type( $image ), 0, 5 ) ) {
			$image = 0;
		}
		if ( ! $image && '' === $name ) {
			continue;
		}
		$clean[] = array(
			'image' => $image,
			'name'  => $name,
			'url'   => $url,
		);
	}
	return array_slice( $clean, 0, 24 );
}

/**
 * Kleur naar RGB.
 *
 * @param string $hex Hexkleur.
 * @return array{0:int,1:int,2:int}|null
 */
function mw_hex_to_rgb( $hex ) {
	if ( ! is_string( $hex ) || ! preg_match( '/^#?([A-Fa-f0-9]{6}|[A-Fa-f0-9]{3})$/', trim( $hex ), $matches ) ) {
		return null;
	}
	$value = $matches[1];
	if ( 3 === strlen( $value ) ) {
		$value = $value[0] . $value[0] . $value[1] . $value[1] . $value[2] . $value[2];
	}
	return array(
		hexdec( substr( $value, 0, 2 ) ),
		hexdec( substr( $value, 2, 2 ) ),
		hexdec( substr( $value, 4, 2 ) ),
	);
}

/**
 * Relatieve helderheid volgens WCAG.
 *
 * @param array $rgb RGB-waarden.
 * @return float
 */
function mw_luminance( $rgb ) {
	$channels = array_map(
		function ( $channel ) {
			$channel = $channel / 255;
			return $channel <= 0.04045 ? $channel / 12.92 : pow( ( $channel + 0.055 ) / 1.055, 2.4 );
		},
		$rgb
	);
	return 0.2126 * $channels[0] + 0.7152 * $channels[1] + 0.0722 * $channels[2];
}

/**
 * Contrastverhouding tussen twee hexkleuren.
 *
 * @param string $first  Eerste kleur.
 * @param string $second Tweede kleur.
 * @return float
 */
function mw_contrast_ratio( $first, $second ) {
	$a = mw_hex_to_rgb( $first );
	$b = mw_hex_to_rgb( $second );
	if ( ! $a || ! $b ) {
		return 0.0;
	}
	$lum_a = mw_luminance( $a );
	$lum_b = mw_luminance( $b );
	$light = max( $lum_a, $lum_b );
	$dark  = min( $lum_a, $lum_b );
	return ( $light + 0.05 ) / ( $dark + 0.05 );
}

/**
 * Leesbare tekstkleur op een achtergrond.
 *
 * @param string $background Hexkleur.
 * @return string
 */
function mw_readable_on( $background ) {
	return mw_contrast_ratio( '#ffffff', $background ) >= mw_contrast_ratio( '#101010', $background ) ? '#ffffff' : '#101010';
}

/**
 * CSS-variabelen uit de instellingen.
 *
 * @param array $options Instellingen.
 * @return string
 */
function mw_style_variables( $options ) {
	$ratios = mw_image_ratios();
	$ratio  = $ratios[ $options['image_ratio'] ] ?? '1 / 1';
	$vars   = array(
		'--mw-width'        => absint( $options['max_width'] ) . 'px',
		'--mw-columns'      => max( 1, min( 3, absint( $options['columns'] ) ) ),
		'--mw-gap'          => absint( $options['gap'] ) . 'px',
		'--mw-radius'       => absint( $options['radius'] ) . 'px',
		'--mw-section'      => absint( $options['section_space'] ) . 'px',
		'--mw-font'         => absint( $options['font_base'] ) . 'px',
		'--mw-heading'      => absint( $options['font_heading'] ) . 'px',
		'--mw-price'        => absint( $options['font_price'] ) . 'px',
		'--mw-header'       => absint( $options['header_height'] ) . 'px',
		'--mw-logo'         => absint( $options['logo_size'] ) . 'px',
		'--mw-button'       => absint( $options['button_height'] ) . 'px',
		'--mw-brand-height' => absint( $options['brand_height'] ) . 'px',
		'--mw-brand-gap'    => absint( $options['brand_gap'] ) . 'px',
		'--mw-brand-columns'=> max( 1, min( 4, absint( $options['brand_columns'] ) ) ),
		'--mw-cat-columns'  => max( 1, min( 3, absint( $options['category_columns'] ) ) ),
		'--mw-ratio'        => $ratio,
		'--mw-bg'           => $options['color_bg'],
		'--mw-surface'      => $options['color_surface'],
		'--mw-text'         => $options['color_text'],
		'--mw-muted'        => $options['color_muted'],
		'--mw-border'       => $options['color_border'],
		'--mw-accent'       => $options['color_accent'],
		'--mw-accent-text'  => mw_readable_on( $options['color_accent'] ),
		'--mw-header-bg'    => $options['color_header'],
		'--mw-header-text'  => $options['color_header_text'],
		'--mw-focus'        => $options['color_accent'],
	);
	$css = '';
	foreach ( $vars as $name => $value ) {
		$css .= $name . ':' . $value . ';';
	}
	return $css;
}

/**
 * Media-URL met terugval op de poster of het eerste beeld.
 *
 * @param int    $id      Attachment-ID.
 * @param string $size    Beeldformaat.
 * @param string $fallback Alternatieve URL.
 * @return string
 */
function mw_media_url( $id, $size = 'large', $fallback = '' ) {
	$id = absint( $id );
	if ( $id ) {
		$url = wp_get_attachment_image_url( $id, $size );
		if ( $url ) {
			return $url;
		}
	}
	return $fallback;
}

/**
 * Schakel de module-assets in. Wordt vanuit de shortcode aangeroepen, zodat
 * pagina's zonder de module geen extra CSS of JavaScript laden.
 *
 * @return void
 */
function mw_enqueue_assets() {
	if ( wp_style_is( 'mw-shop', 'enqueued' ) ) {
		return;
	}
	wp_enqueue_style( 'mw-shop', MW_URL . 'assets/frontend.css', array(), MW_VERSION );
	wp_enqueue_script( 'mw-shop', MW_URL . 'assets/frontend.js', array(), MW_VERSION, true );
	if ( function_exists( 'wc_get_cart_url' ) ) {
		wp_enqueue_script( 'wc-add-to-cart' );
		wp_enqueue_script( 'wc-cart-fragments' );
		wp_localize_script(
			'mw-shop',
			'mwShop',
			array(
				'storeApi' => esc_url_raw( rest_url( 'wc/store/v1/products' ) ),
				'shopUrl'  => esc_url_raw( wc_get_page_permalink( 'shop' ) ),
				'strings'  => array(
					'loading' => __( 'Producten zoeken…', 'mobiele-winkel' ),
					'empty'   => __( 'Geen producten gevonden. Probeer een andere zoekterm.', 'mobiele-winkel' ),
					'error'   => __( 'Zoeken lukt nu niet. Gebruik de zoekknop om naar de winkel te gaan.', 'mobiele-winkel' ),
					'results' => __( '%d producten gevonden.', 'mobiele-winkel' ),
					'one'     => __( '1 product gevonden.', 'mobiele-winkel' ),
				),
			)
		);
	}
}

/**
 * Houd het winkelwagenaantal in de module actueel na een toevoeging.
 */
add_filter(
	'woocommerce_add_to_cart_fragments',
	function ( $fragments ) {
		if ( ! function_exists( 'WC' ) || ! WC()->cart ) {
			return $fragments;
		}
		$count = WC()->cart->get_cart_contents_count();
		$total = $count > 0 ? WC()->cart->get_cart_subtotal() : '';
		$fragments['span.mw-cart-count'] = '<span class="mw-cart-count">' . absint( $count ) . '</span>';
		$fragments['span.mw-cart-total'] = '<span class="mw-cart-total">' . wp_kses_post( $total ) . '</span>';
		return $fragments;
	}
);

/**
 * Zet bij activatie de standaardwaarden klaar. Bestaande keuzes blijven staan.
 */
function mw_activate() {
	if ( false === get_option( 'mw_settings' ) ) {
		add_option( 'mw_settings', mw_defaults() );
	}
}
register_activation_hook( __FILE__, 'mw_activate' );
