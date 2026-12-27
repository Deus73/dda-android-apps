<?php
/**
 * Validatie van de instellingen.
 *
 * @package MobieleWinkel
 */

defined( 'ABSPATH' ) || exit;

/**
 * Beperk een getal tot een bereik.
 *
 * @param mixed $value    Invoer.
 * @param int   $default  Terugvalwaarde.
 * @param int   $minimum  Ondergrens.
 * @param int   $maximum  Bovengrens.
 * @return int
 */
function mw_clamp_int( $value, $default, $minimum, $maximum ) {
	if ( ! is_numeric( $value ) ) {
		return $default;
	}
	return max( $minimum, min( $maximum, absint( $value ) ) );
}

/**
 * Valideer een hexkleur met terugval.
 *
 * @param mixed  $value    Invoer.
 * @param string $fallback Terugvalkleur.
 * @return string
 */
function mw_sanitize_color( $value, $fallback ) {
	$color = sanitize_hex_color( is_string( $value ) ? $value : '' );
	return $color ? $color : $fallback;
}

/**
 * Valideer een media-ID op soort.
 *
 * @param mixed  $value Invoer.
 * @param string $type  image of video.
 * @return int
 */
function mw_sanitize_media( $value, $type ) {
	$id = absint( $value );
	if ( ! $id ) {
		return 0;
	}
	$mime = (string) get_post_mime_type( $id );
	return str_starts_with( $mime, $type . '/' ) ? $id : 0;
}

/**
 * Valideer een lijst categorie-slugs tegen de bestaande winkelcategorieën.
 *
 * @param mixed $value Invoer.
 * @return array
 */
function mw_sanitize_categories( $value ) {
	$clean = array();
	if ( ! is_array( $value ) || ! taxonomy_exists( 'product_cat' ) ) {
		return $clean;
	}
	foreach ( $value as $slug ) {
		$slug = sanitize_title( $slug );
		if ( $slug && term_exists( $slug, 'product_cat' ) && ! in_array( $slug, $clean, true ) ) {
			$clean[] = $slug;
		}
	}
	return $clean;
}

/**
 * Valideer de merkenrijen. Volgorde blijft behouden.
 *
 * @param mixed $rows Invoer.
 * @return array
 */
function mw_sanitize_brands( $rows ) {
	$clean = array();
	if ( ! is_array( $rows ) ) {
		return $clean;
	}
	foreach ( $rows as $row ) {
		if ( ! is_array( $row ) ) {
			continue;
		}
		$image = mw_sanitize_media( $row['image'] ?? 0, 'image' );
		$name  = sanitize_text_field( $row['name'] ?? '' );
		$url   = esc_url_raw( $row['url'] ?? '' );
		if ( ! $image && '' === $name ) {
			continue;
		}
		$clean[] = array(
			'image' => $image,
			'name'  => $name,
			'url'   => $url,
		);
		if ( 24 === count( $clean ) ) {
			break;
		}
	}
	return $clean;
}

/**
 * Valideer het volledige formulier en geef een schone set terug.
 *
 * @param array $raw Onbewerkte POST-waarden.
 * @return array
 */
function mw_sanitize_settings( $raw ) {
	$defaults = mw_defaults();
	$clean    = array();

	$clean['enabled']      = empty( $raw['enabled'] ) ? 0 : 1;
	$clean['hide_desktop'] = empty( $raw['hide_desktop'] ) ? 0 : 1;
	$clean['width_mode']   = in_array( $raw['width_mode'] ?? '', array( 'phone', 'full' ), true ) ? $raw['width_mode'] : $defaults['width_mode'];

	$clean['max_width']     = mw_clamp_int( $raw['max_width'] ?? 0, $defaults['max_width'], 320, 720 );
	$clean['columns']       = mw_clamp_int( $raw['columns'] ?? 0, $defaults['columns'], 1, 3 );
	$clean['gap']           = mw_clamp_int( $raw['gap'] ?? 0, $defaults['gap'], 0, 40 );
	$clean['radius']        = mw_clamp_int( $raw['radius'] ?? 0, $defaults['radius'], 0, 28 );
	$clean['section_space'] = mw_clamp_int( $raw['section_space'] ?? 0, $defaults['section_space'], 8, 48 );
	$clean['font_base']     = mw_clamp_int( $raw['font_base'] ?? 0, $defaults['font_base'], 12, 20 );
	$clean['font_heading']  = mw_clamp_int( $raw['font_heading'] ?? 0, $defaults['font_heading'], 16, 36 );
	$clean['font_price']    = mw_clamp_int( $raw['font_price'] ?? 0, $defaults['font_price'], 12, 24 );
	$clean['header_height'] = mw_clamp_int( $raw['header_height'] ?? 0, $defaults['header_height'], 44, 96 );
	$clean['logo_size']     = mw_clamp_int( $raw['logo_size'] ?? 0, $defaults['logo_size'], 20, 120 );
	$clean['button_height'] = mw_clamp_int( $raw['button_height'] ?? 0, $defaults['button_height'], 36, 64 );
	$clean['brand_height']  = mw_clamp_int( $raw['brand_height'] ?? 0, $defaults['brand_height'], 16, 64 );
	$clean['brand_gap']     = mw_clamp_int( $raw['brand_gap'] ?? 0, $defaults['brand_gap'], 4, 32 );
	$clean['brand_columns'] = mw_clamp_int( $raw['brand_columns'] ?? 0, $defaults['brand_columns'], 1, 4 );
	$clean['category_columns'] = mw_clamp_int( $raw['category_columns'] ?? 0, $defaults['category_columns'], 1, 3 );
	$clean['image_ratio']   = array_key_exists( $raw['image_ratio'] ?? '', mw_image_ratios() ) ? $raw['image_ratio'] : $defaults['image_ratio'];

	$clean['logo_id']        = mw_sanitize_media( $raw['logo_id'] ?? 0, 'image' );
	$clean['hero_id']        = mw_sanitize_media( $raw['hero_id'] ?? 0, 'image' );
	$clean['hero_video_id']  = mw_sanitize_media( $raw['hero_video_id'] ?? 0, 'video' );
	$clean['hero_poster_id'] = mw_sanitize_media( $raw['hero_poster_id'] ?? 0, 'image' );

	foreach ( array( 'shop_title', 'tagline', 'announcement', 'hero_title', 'hero_cta_label', 'brands_title' ) as $key ) {
		$clean[ $key ] = sanitize_text_field( $raw[ $key ] ?? '' );
	}
	foreach ( array( 'hero_text', 'footer_text' ) as $key ) {
		$clean[ $key ] = sanitize_textarea_field( $raw[ $key ] ?? '' );
	}
	foreach ( array( 'announcement_url', 'hero_cta_url' ) as $key ) {
		$clean[ $key ] = esc_url_raw( $raw[ $key ] ?? '' );
	}

	$clean['brands']      = mw_sanitize_brands( $raw['brands'] ?? array() );
	$clean['show_brands'] = empty( $raw['show_brands'] ) ? 0 : 1;

	$clean['categories']       = mw_sanitize_categories( $raw['categories'] ?? array() );
	$clean['show_categories']  = empty( $raw['show_categories'] ) ? 0 : 1;

	// Volgorde uit de sleepbare lijst; categorieën zonder opgegeven plek sluiten aan.
	$order = array_map( 'sanitize_title', (array) ( $raw['category_order'] ?? array() ) );
	if ( $order ) {
		$sorted = array();
		foreach ( $order as $slug ) {
			if ( in_array( $slug, $clean['categories'], true ) && ! in_array( $slug, $sorted, true ) ) {
				$sorted[] = $slug;
			}
		}
		foreach ( $clean['categories'] as $slug ) {
			if ( ! in_array( $slug, $sorted, true ) ) {
				$sorted[] = $slug;
			}
		}
		$clean['categories'] = $sorted;
	}

	$clean['product_source'] = array_key_exists( $raw['product_source'] ?? '', mw_product_sources() ) ? $raw['product_source'] : $defaults['product_source'];
	$clean['product_category'] = sanitize_title( $raw['product_category'] ?? '' );
	if ( $clean['product_category'] && ( ! taxonomy_exists( 'product_cat' ) || ! term_exists( $clean['product_category'], 'product_cat' ) ) ) {
		$clean['product_category'] = '';
	}
	$clean['product_count']    = mw_clamp_int( $raw['product_count'] ?? 0, $defaults['product_count'], 1, 24 );
	$clean['show_products']    = empty( $raw['show_products'] ) ? 0 : 1;
	$clean['show_add_to_cart'] = empty( $raw['show_add_to_cart'] ) ? 0 : 1;
	$clean['show_stock']       = empty( $raw['show_stock'] ) ? 0 : 1;

	$color_keys = array( 'color_bg', 'color_surface', 'color_text', 'color_muted', 'color_border', 'color_accent', 'color_header', 'color_header_text' );
	foreach ( $color_keys as $key ) {
		$clean[ $key ] = mw_sanitize_color( $raw[ $key ] ?? '', $defaults[ $key ] );
	}

	// Tekst moet leesbaar blijven, ook als iemand per ongeluk twee lichte tinten kiest.
	if ( mw_contrast_ratio( $clean['color_text'], $clean['color_surface'] ) < 4.5 ) {
		$clean['color_text'] = $defaults['color_text'];
	}
	if ( mw_contrast_ratio( $clean['color_muted'], $clean['color_surface'] ) < 4.5 ) {
		$clean['color_muted'] = $defaults['color_muted'];
	}
	if ( mw_contrast_ratio( $clean['color_header_text'], $clean['color_header'] ) < 4.5 ) {
		$clean['color_header_text'] = $defaults['color_header_text'];
	}

	$clean['show_announcement'] = empty( $raw['show_announcement'] ) ? 0 : 1;
	$clean['show_hero']         = empty( $raw['show_hero'] ) ? 0 : 1;
	$clean['show_footer']       = empty( $raw['show_footer'] ) ? 0 : 1;
	$clean['show_sticky_cart']  = empty( $raw['show_sticky_cart'] ) ? 0 : 1;
	$clean['show_search']       = empty( $raw['show_search'] ) ? 0 : 1;
	$clean['motion']            = empty( $raw['motion'] ) ? 0 : 1;

	return $clean;
}
