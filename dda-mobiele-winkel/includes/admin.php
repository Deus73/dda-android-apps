<?php
/**
 * Beheerpagina met live telefoonvoorbeeld.
 *
 * @package MobieleWinkel
 */

defined( 'ABSPATH' ) || exit;

/**
 * Menu-item onder WooCommerce.
 */
add_action(
	'admin_menu',
	function () {
		add_submenu_page(
			'woocommerce',
			__( 'Mobiele winkel', 'mobiele-winkel' ),
			__( 'Mobiele winkel', 'mobiele-winkel' ),
			'manage_woocommerce',
			'mobiele-winkel',
			'mw_render_admin_page'
		);
	}
);

/**
 * Beheerassets alleen op de eigen pagina.
 *
 * @param string $hook Huidige pagina.
 */
add_action(
	'admin_enqueue_scripts',
	function ( $hook ) {
		if ( 'woocommerce_page_mobiele-winkel' !== $hook ) {
			return;
		}
		wp_enqueue_media();
		wp_enqueue_style( 'mw-admin', MW_URL . 'assets/admin.css', array(), MW_VERSION );
		wp_enqueue_script( 'mw-admin', MW_URL . 'assets/admin.js', array( 'jquery' ), MW_VERSION, true );
		wp_localize_script(
			'mw-admin',
			'mwAdmin',
			array(
				'chooseImage' => __( 'Afbeelding kiezen', 'mobiele-winkel' ),
				'chooseLogo'  => __( 'Logo kiezen', 'mobiele-winkel' ),
				'chooseMedia' => __( 'Media kiezen', 'mobiele-winkel' ),
				'replace'     => __( 'Vervangen', 'mobiele-winkel' ),
				'remove'      => __( 'Verwijderen', 'mobiele-winkel' ),
				'noImage'     => __( 'Geen media gekozen', 'mobiele-winkel' ),
				'confirmRemove' => __( 'Dit merk verwijderen?', 'mobiele-winkel' ),
			)
		);
	}
);

/**
 * Opslaan via admin-post, met nonce en capaciteitscontrole.
 */
add_action(
	'admin_post_mw_save',
	function () {
		if ( ! current_user_can( 'manage_woocommerce' ) ) {
			wp_die( esc_html__( 'Je hebt geen toegang tot deze instellingen.', 'mobiele-winkel' ) );
		}
		check_admin_referer( 'mw_save_settings' );
		$raw = isset( $_POST['mw'] ) && is_array( $_POST['mw'] ) ? wp_unslash( $_POST['mw'] ) : array();
		update_option( 'mw_settings', mw_sanitize_settings( $raw ) );
		wp_safe_redirect(
			add_query_arg(
				array(
					'page'     => 'mobiele-winkel',
					'mw_saved' => '1',
				),
				admin_url( 'admin.php' )
			)
		);
		exit;
	}
);

/**
 * Bevestiging na opslaan.
 */
add_action(
	'admin_notices',
	function () {
		if ( isset( $_GET['mw_saved'] ) && '1' === $_GET['mw_saved'] && isset( $_GET['page'] ) && 'mobiele-winkel' === $_GET['page'] ) {
			echo '<div class="notice notice-success is-dismissible"><p>' . esc_html__( 'Mobiele winkel opgeslagen.', 'mobiele-winkel' ) . '</p></div>';
		}
	}
);

/**
 * Eén regel in het formulier.
 *
 * @param string $label Label.
 * @param string $control Invoer-HTML.
 * @param string $description Toelichting.
 */
function mw_admin_row( $label, $control, $description = '' ) {
	echo '<tr><th scope="row">' . esc_html( $label ) . '</th><td>' . $control; // phpcs:ignore WordPress.Security.EscapeOutput.OutputNotEscaped -- Build by the field helpers below.
	if ( $description ) {
		echo '<p class="description">' . esc_html( $description ) . '</p>';
	}
	echo '</td></tr>';
}

/**
 * Tekstveld.
 *
 * @param string $key     Instellingssleutel.
 * @param array  $options Huidige waarden.
 * @param string $type    input type.
 */
function mw_text_field( $key, $options, $type = 'text' ) {
	return sprintf(
		'<input class="regular-text" type="%1$s" id="mw-%2$s" name="mw[%2$s]" value="%3$s" />',
		esc_attr( $type ),
		esc_attr( $key ),
		esc_attr( $options[ $key ] ?? '' )
	);
}

/**
 * Tekstvak.
 *
 * @param string $key     Instellingssleutel.
 * @param array  $options Huidige waarden.
 */
function mw_textarea_field( $key, $options ) {
	return sprintf(
		'<textarea class="large-text" rows="3" id="mw-%1$s" name="mw[%1$s]">%2$s</textarea>',
		esc_attr( $key ),
		esc_textarea( $options[ $key ] ?? '' )
	);
}

/**
 * Getal met schuif en live waarde.
 *
 * @param string $key     Instellingssleutel.
 * @param array  $options Huidige waarden.
 * @param int    $min     Minimum.
 * @param int    $max     Maximum.
 * @param int    $step    Stap.
 * @param string $unit    Eenheid.
 */
function mw_number_field( $key, $options, $min, $max, $step = 1, $unit = 'px' ) {
	$value = absint( $options[ $key ] ?? $min );
	return sprintf(
		'<span class="mw-range"><input type="range" min="%1$d" max="%2$d" step="%3$d" value="%4$d" data-mw-range="mw-%5$s" aria-controls="mw-%5$s" /><input type="number" class="small-text" min="%1$d" max="%2$d" step="%3$d" id="mw-%5$s" name="mw[%5$s]" value="%4$d" data-mw-number="mw-%5$s" /><span class="mw-unit">%6$s</span></span>',
		$min,
		$max,
		$step,
		$value,
		esc_attr( $key ),
		esc_html( $unit )
	);
}

/**
 * Kleurveld met hexwaarde.
 *
 * @param string $key     Instellingssleutel.
 * @param array  $options Huidige waarden.
 */
function mw_color_field( $key, $options ) {
	$value = esc_attr( $options[ $key ] ?? '' );
	return sprintf(
		'<span class="mw-color"><input type="color" id="mw-%1$s" name="mw[%1$s]" value="%2$s" data-mw-color="%1$s" /><code>%2$s</code></span>',
		esc_attr( $key ),
		$value
	);
}

/**
 * Selectveld.
 *
 * @param string $key     Instellingssleutel.
 * @param array  $options Huidige waarden.
 * @param array  $choices Keuzes.
 */
function mw_select_field( $key, $options, $choices ) {
	$html = sprintf( '<select id="mw-%1$s" name="mw[%1$s]">', esc_attr( $key ) );
	foreach ( $choices as $value => $label ) {
		$html .= sprintf(
			'<option value="%1$s" %2$s>%3$s</option>',
			esc_attr( $value ),
			selected( $options[ $key ] ?? '', $value, false ),
			esc_html( $label )
		);
	}
	return $html . '</select>';
}

/**
 * Aan/uit-schakelaar.
 *
 * @param string $key     Instellingssleutel.
 * @param array  $options Huidige waarden.
 * @param string $label   Zichtbaar label.
 * @param string $target  Preview-doel dat meeschakelt.
 */
function mw_checkbox_field( $key, $options, $label, $target = '' ) {
	return sprintf(
		'<label class="mw-switch"><input type="checkbox" id="mw-%1$s" name="mw[%1$s]" value="1" %2$s %3$s /><span>%4$s</span></label>',
		esc_attr( $key ),
		checked( ! empty( $options[ $key ] ), true, false ),
		$target ? 'data-mw-toggle="' . esc_attr( $target ) . '"' : '',
		esc_html( $label )
	);
}

/**
 * Mediaveld met mediabibliotheek.
 *
 * @param string $key     Instellingssleutel.
 * @param array  $options Huidige waarden.
 * @param string $type    image of video.
 * @param string $label   Knoplabel.
 */
function mw_media_field( $key, $options, $type, $label ) {
	$id  = absint( $options[ $key ] ?? 0 );
	$url = $id ? wp_get_attachment_image_url( $id, 'medium' ) : '';
	if ( 'video' === $type ) {
		$url = '';
	}
	if ( $id && 'video' === $type ) {
		$filename = basename( (string) get_attached_file( $id ) );
		$empty    = $filename ? $filename : __( 'Video gekozen', 'mobiele-winkel' );
	} else {
		$empty = __( 'Geen media gekozen', 'mobiele-winkel' );
	}
	$thumb = $url ? '<img src="' . esc_url( $url ) . '" alt="" />' : '<span class="mw-media-empty">' . esc_html( $empty ) . '</span>';
	return sprintf(
		'<span class="mw-media-field" data-type="%1$s"><input type="hidden" id="mw-%2$s" name="mw[%2$s]" value="%3$d" data-mw-media="%2$s" /><span class="mw-media-thumb" data-mw-thumb="%2$s">%4$s</span><button type="button" class="button mw-media-button">%5$s</button> <button type="button" class="button-link mw-media-clear"%6$s>%7$s</button></span>',
		esc_attr( $type ),
		esc_attr( $key ),
		$id,
		$thumb,
		esc_html( $label ),
		$id ? '' : ' hidden',
		esc_html__( 'Verwijderen', 'mobiele-winkel' )
	);
}

/**
 * De beheerpagina.
 */
function mw_render_admin_page() {
	if ( ! current_user_can( 'manage_woocommerce' ) ) {
		return;
	}

	$options = mw_options();
	$terms   = taxonomy_exists( 'product_cat' ) ? get_terms( array( 'taxonomy' => 'product_cat', 'hide_empty' => false ) ) : array();
	$terms   = is_wp_error( $terms ) ? array() : $terms;
	$brands  = mw_brand_rows( $options['brands'] );
	$logo_url = $options['logo_id'] ? wp_get_attachment_image_url( $options['logo_id'], 'medium' ) : '';
	if ( ! $logo_url ) {
		$site_logo = absint( get_theme_mod( 'custom_logo' ) );
		$logo_url  = $site_logo ? wp_get_attachment_image_url( $site_logo, 'medium' ) : '';
	}
	$hero_url = mw_media_url( $options['hero_id'], 'medium', mw_media_url( $options['hero_poster_id'], 'medium' ) );
	$contrast = mw_contrast_ratio( $options['color_text'], $options['color_surface'] );
	?>
	<div class="wrap mw-admin">
		<h1><?php echo esc_html__( 'Mobiele winkel', 'mobiele-winkel' ); ?></h1>
		<p class="mw-intro"><?php echo esc_html__( 'Stel de mobiele webwinkel in en bekijk het resultaat direct in het voorbeeld. Plaats de module met de shortcode [mobiele_winkel] op een pagina of in een blok.', 'mobiele-winkel' ); ?></p>

		<form method="post" action="<?php echo esc_url( admin_url( 'admin-post.php' ) ); ?>" class="mw-layout">
			<input type="hidden" name="action" value="mw_save" />
			<?php wp_nonce_field( 'mw_save_settings' ); ?>

			<div class="mw-form">

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Algemeen', 'mobiele-winkel' ); ?></h2>
					<table class="form-table" role="presentation">
						<?php
						mw_admin_row( __( 'Module', 'mobiele-winkel' ), mw_checkbox_field( 'enabled', $options, __( 'Mobiele winkel tonen op de pagina', 'mobiele-winkel' ) ) );
						mw_admin_row( __( 'Breedte', 'mobiele-winkel' ), mw_select_field( 'width_mode', $options, array( 'phone' => __( 'Telefoonbreedte, gecentreerd', 'mobiele-winkel' ), 'full' => __( 'Volle breedte van het onderdeel', 'mobiele-winkel' ) ) ), __( 'Telefoonbreedte houdt de winkel compact, ook op een groot scherm.', 'mobiele-winkel' ) );
						mw_admin_row( __( 'Maximale breedte', 'mobiele-winkel' ), mw_number_field( 'max_width', $options, 320, 720 ) );
						mw_admin_row( __( 'Alleen op mobiel', 'mobiele-winkel' ), mw_checkbox_field( 'hide_desktop', $options, __( 'Verberg boven 782 px', 'mobiele-winkel' ) ), __( 'Laat het thema op desktop de gewone winkel tonen.', 'mobiele-winkel' ) );
						?>
					</table>
				</div>

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Raster en maten', 'mobiele-winkel' ); ?></h2>
					<table class="form-table" role="presentation">
						<?php
						mw_admin_row( __( 'Productkolommen', 'mobiele-winkel' ), mw_number_field( 'columns', $options, 1, 3, 1, '' ) );
						mw_admin_row( __( 'Tussenruimte', 'mobiele-winkel' ), mw_number_field( 'gap', $options, 0, 40 ) );
						mw_admin_row( __( 'Hoekradius', 'mobiele-winkel' ), mw_number_field( 'radius', $options, 0, 28 ) );
						mw_admin_row( __( 'Ruimte per sectie', 'mobiele-winkel' ), mw_number_field( 'section_space', $options, 8, 48 ) );
						mw_admin_row( __( 'Beeldverhouding productfoto', 'mobiele-winkel' ), mw_select_field( 'image_ratio', $options, array( '1-1' => 'Vierkant (1:1)', '4-5' => 'Staand (4:5)', '3-4' => 'Staand (3:4)', '16-9' => 'Liggend (16:9)' ) ) );
						mw_admin_row( __( 'Basistekst', 'mobiele-winkel' ), mw_number_field( 'font_base', $options, 12, 20 ) );
						mw_admin_row( __( 'Koppen', 'mobiele-winkel' ), mw_number_field( 'font_heading', $options, 16, 36 ) );
						mw_admin_row( __( 'Prijs', 'mobiele-winkel' ), mw_number_field( 'font_price', $options, 12, 24 ) );
						mw_admin_row( __( 'Kopteksthoogte', 'mobiele-winkel' ), mw_number_field( 'header_height', $options, 44, 96 ) );
						mw_admin_row( __( 'Logogrootte', 'mobiele-winkel' ), mw_number_field( 'logo_size', $options, 20, 120 ) );
						mw_admin_row( __( 'Knophoogte', 'mobiele-winkel' ), mw_number_field( 'button_height', $options, 36, 64 ) );
						mw_admin_row( __( 'Merkelogo-hoogte', 'mobiele-winkel' ), mw_number_field( 'brand_height', $options, 16, 64 ) );
						mw_admin_row( __( 'Merkelogo-afstand', 'mobiele-winkel' ), mw_number_field( 'brand_gap', $options, 4, 32 ) );
						mw_admin_row( __( 'Merkelogo-kolommen', 'mobiele-winkel' ), mw_number_field( 'brand_columns', $options, 1, 4, 1, '' ) );
						mw_admin_row( __( 'Categoriekolommen', 'mobiele-winkel' ), mw_number_field( 'category_columns', $options, 1, 3, 1, '' ) );
						?>
					</table>
				</div>

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Media', 'mobiele-winkel' ); ?></h2>
					<table class="form-table" role="presentation">
						<?php
						mw_admin_row( __( 'Logo', 'mobiele-winkel' ), mw_media_field( 'logo_id', $options, 'image', __( 'Afbeelding kiezen', 'mobiele-winkel' ) ), __( 'Leeg gebruikt het site-logo van het thema.', 'mobiele-winkel' ) );
						mw_admin_row( __( 'Hero-afbeelding', 'mobiele-winkel' ), mw_media_field( 'hero_id', $options, 'image', __( 'Afbeelding kiezen', 'mobiele-winkel' ) ) );
						mw_admin_row( __( 'Hero-video', 'mobiele-winkel' ), mw_media_field( 'hero_video_id', $options, 'video', __( 'Video kiezen', 'mobiele-winkel' ) ), __( 'Een video speelt nooit automatisch en heeft altijd bediening.', 'mobiele-winkel' ) );
						mw_admin_row( __( 'Videoposter', 'mobiele-winkel' ), mw_media_field( 'hero_poster_id', $options, 'image', __( 'Afbeelding kiezen', 'mobiele-winkel' ) ), __( 'Poster of terugvalbeeld als de video nog niet speelt.', 'mobiele-winkel' ) );
						?>
					</table>
				</div>

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Teksten en links', 'mobiele-winkel' ); ?></h2>
					<table class="form-table" role="presentation">
						<?php
						mw_admin_row( __( 'Winkelnaam', 'mobiele-winkel' ), mw_text_field( 'shop_title', $options ) );
						mw_admin_row( __( 'Ondertitel', 'mobiele-winkel' ), mw_text_field( 'tagline', $options ) );
						mw_admin_row( __( 'Mededeling', 'mobiele-winkel' ), mw_text_field( 'announcement', $options ) );
						mw_admin_row( __( 'Link mededeling', 'mobiele-winkel' ), mw_text_field( 'announcement_url', $options, 'url' ), __( 'Optioneel. Leeg houdt de mededeling zonder link.', 'mobiele-winkel' ) );
						mw_admin_row( __( 'Hero-kop', 'mobiele-winkel' ), mw_text_field( 'hero_title', $options ) );
						mw_admin_row( __( 'Hero-tekst', 'mobiele-winkel' ), mw_textarea_field( 'hero_text', $options ) );
						mw_admin_row( __( 'Knoptekst', 'mobiele-winkel' ), mw_text_field( 'hero_cta_label', $options ) );
						mw_admin_row( __( 'Knoplink', 'mobiele-winkel' ), mw_text_field( 'hero_cta_url', $options, 'url' ), __( 'Leeg verwijst naar de winkelpagina.', 'mobiele-winkel' ) );
						mw_admin_row( __( 'Merkenkop', 'mobiele-winkel' ), mw_text_field( 'brands_title', $options ) );
						mw_admin_row( __( 'Voettekst', 'mobiele-winkel' ), mw_textarea_field( 'footer_text', $options ) );
						?>
					</table>
				</div>

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Merkelogo\'s', 'mobiele-winkel' ); ?></h2>
					<p class="description"><?php echo esc_html__( 'Voeg merken toe met een logo, naam en optionele link. De volgorde hier is de volgorde in de winkel.', 'mobiele-winkel' ); ?></p>
					<div id="mw-brands" class="mw-brands-editor">
						<?php foreach ( $brands as $index => $brand ) : ?>
							<?php echo mw_brand_row_markup( $index, $brand ); // Escaped per field. ?>
						<?php endforeach; ?>
					</div>
					<p><button type="button" class="button" id="mw-add-brand"><?php echo esc_html__( 'Merk toevoegen', 'mobiele-winkel' ); ?></button></p>
					<p><?php echo esc_html( sprintf( __( 'Maximaal %d merken.', 'mobiele-winkel' ), 24 ) ); ?></p>
				</div>

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Categorieën', 'mobiele-winkel' ); ?></h2>
					<p class="description"><?php echo esc_html__( 'Vink de categorieën aan die als tegels verschijnen. Verplaats ze met Omhoog en Omlaag.', 'mobiele-winkel' ); ?></p>
					<div id="mw-categories" class="mw-category-editor">
						<?php
						$chosen = (array) $options['categories'];
						foreach ( $chosen as $slug ) :
							$term = get_term_by( 'slug', $slug, 'product_cat' );
							if ( ! $term || is_wp_error( $term ) ) {
								continue;
							}
							echo mw_category_row_markup( $term, true ); // Escaped per field.
						endforeach;
						foreach ( $terms as $term ) :
							if ( in_array( $term->slug, $chosen, true ) ) {
								continue;
							}
							echo mw_category_row_markup( $term, false ); // Escaped per field.
						endforeach;
						?>
					</div>
					<?php if ( empty( $terms ) ) : ?>
						<p><?php echo esc_html__( 'Er zijn nog geen productcategorieën.', 'mobiele-winkel' ); ?></p>
					<?php endif; ?>
				</div>

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Producten', 'mobiele-winkel' ); ?></h2>
					<table class="form-table" role="presentation">
						<?php
						mw_admin_row( __( 'Selectie', 'mobiele-winkel' ), mw_select_field( 'product_source', $options, mw_product_sources() ) );
						$cat_choices = array( '' => __( 'Geen specifieke categorie', 'mobiele-winkel' ) );
						foreach ( $terms as $term ) {
							$cat_choices[ $term->slug ] = $term->name;
						}
						mw_admin_row( __( 'Categorie', 'mobiele-winkel' ), mw_select_field( 'product_category', $options, $cat_choices ), __( 'Gebruikt bij de selectie Eén categorie.', 'mobiele-winkel' ) );
						mw_admin_row( __( 'Aantal', 'mobiele-winkel' ), mw_number_field( 'product_count', $options, 1, 24, 1, '' ) );
						mw_admin_row( __( 'Producten', 'mobiele-winkel' ), mw_checkbox_field( 'show_products', $options, __( 'Productraster tonen', 'mobiele-winkel' ), 'products' ) );
						mw_admin_row( __( 'Koopknop', 'mobiele-winkel' ), mw_checkbox_field( 'show_add_to_cart', $options, __( 'Toevoegen aan winkelwagen tonen', 'mobiele-winkel' ) ) );
						mw_admin_row( __( 'Voorraad', 'mobiele-winkel' ), mw_checkbox_field( 'show_stock', $options, __( 'Voorraadregel tonen', 'mobiele-winkel' ) ) );
						?>
					</table>
				</div>

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Kleuren', 'mobiele-winkel' ); ?></h2>
					<table class="form-table" role="presentation">
						<?php
						mw_admin_row( __( 'Achtergrond', 'mobiele-winkel' ), mw_color_field( 'color_bg', $options ) );
						mw_admin_row( __( 'Kaarten', 'mobiele-winkel' ), mw_color_field( 'color_surface', $options ) );
						mw_admin_row( __( 'Tekst', 'mobiele-winkel' ), mw_color_field( 'color_text', $options ) );
						mw_admin_row( __( 'Gedempte tekst', 'mobiele-winkel' ), mw_color_field( 'color_muted', $options ) );
						mw_admin_row( __( 'Randen', 'mobiele-winkel' ), mw_color_field( 'color_border', $options ) );
						mw_admin_row( __( 'Accent', 'mobiele-winkel' ), mw_color_field( 'color_accent', $options ) );
						mw_admin_row( __( 'Koptekst', 'mobiele-winkel' ), mw_color_field( 'color_header', $options ) );
						mw_admin_row( __( 'Koptekst-tekst', 'mobiele-winkel' ), mw_color_field( 'color_header_text', $options ) );
						?>
					</table>
					<p class="mw-contrast" id="mw-contrast" data-initial="<?php echo esc_attr( number_format_i18n( $contrast, 2 ) ); ?>">
						<?php
						printf(
							/* translators: %s: contrast ratio. */
							esc_html__( 'Contrast tekst op kaarten: %s:1.', 'mobiele-winkel' ),
							esc_html( number_format_i18n( $contrast, 2 ) )
						);
						?>
						<span><?php echo esc_html__( 'Onder 4,5:1 zet de plugin de tekstkleur terug naar de geteste standaard.', 'mobiele-winkel' ); ?></span>
					</p>
				</div>

				<div class="mw-panel">
					<h2><?php echo esc_html__( 'Zichtbaarheid', 'mobiele-winkel' ); ?></h2>
					<table class="form-table" role="presentation">
						<?php
						mw_admin_row( __( 'Mededeling', 'mobiele-winkel' ), mw_checkbox_field( 'show_announcement', $options, __( 'Balk bovenaan tonen', 'mobiele-winkel' ), 'announcement' ) );
						mw_admin_row( __( 'Hero', 'mobiele-winkel' ), mw_checkbox_field( 'show_hero', $options, __( 'Hero tonen', 'mobiele-winkel' ), 'hero' ) );
						mw_admin_row( __( 'Zoeken', 'mobiele-winkel' ), mw_checkbox_field( 'show_search', $options, __( 'Zoekknop tonen', 'mobiele-winkel' ), 'search' ) );
						mw_admin_row( __( 'Merken', 'mobiele-winkel' ), mw_checkbox_field( 'show_brands', $options, __( 'Merkenstrook tonen', 'mobiele-winkel' ), 'brands' ) );
						mw_admin_row( __( 'Categorieën', 'mobiele-winkel' ), mw_checkbox_field( 'show_categories', $options, __( 'Categorietegels tonen', 'mobiele-winkel' ), 'categories' ) );
						mw_admin_row( __( 'Voettekst', 'mobiele-winkel' ), mw_checkbox_field( 'show_footer', $options, __( 'Voettekst tonen', 'mobiele-winkel' ), 'footer' ) );
						mw_admin_row( __( 'Winkelwagenbalk', 'mobiele-winkel' ), mw_checkbox_field( 'show_sticky_cart', $options, __( 'Vaste winkelwagenbalk tonen', 'mobiele-winkel' ), 'sticky' ) );
						mw_admin_row( __( 'Beweging', 'mobiele-winkel' ), mw_checkbox_field( 'motion', $options, __( 'Korte overgangen toestaan', 'mobiele-winkel' ) ), __( 'Bezoekers met reduced motion krijgen altijd geen beweging.', 'mobiele-winkel' ) );
						?>
					</table>
				</div>

				<p class="mw-actions"><?php echo submit_button( __( 'Instellingen opslaan', 'mobiele-winkel' ), 'primary', 'submit', false ); // phpcs:ignore WordPress.Security.EscapeOutput.OutputNotEscaped ?></p>
			</div>

			<aside class="mw-preview-column" aria-label="<?php echo esc_attr__( 'Voorbeeld van de mobiele winkel', 'mobiele-winkel' ); ?>">
				<p class="mw-preview-label"><?php echo esc_html__( 'Voorbeeld', 'mobiele-winkel' ); ?></p>
				<div class="mw-phone" style="<?php echo esc_attr( mw_style_variables( $options ) ); ?>">
					<div class="mw-phone__screen">
						<div class="mw-preview-announcement" data-mw-preview="announcement"><?php echo esc_html( $options['announcement'] ); ?></div>
						<div class="mw-preview-header">
							<span class="mw-preview-logo" data-mw-preview="logo">
								<?php if ( $logo_url ) : ?>
									<img src="<?php echo esc_url( $logo_url ); ?>" alt="" />
								<?php else : ?>
									<?php echo esc_html( $options['shop_title'] ); ?>
								<?php endif; ?>
							</span>
							<span class="mw-preview-header__icons">
								<span class="mw-preview-icon" data-mw-preview="search" aria-hidden="true">⌕</span>
								<span class="mw-preview-icon" aria-hidden="true">▤</span>
							</span>
						</div>
						<div class="mw-preview-hero" data-mw-preview="hero">
							<div class="mw-preview-hero__media">
								<?php if ( $hero_url ) : ?>
									<img src="<?php echo esc_url( $hero_url ); ?>" alt="" />
								<?php else : ?>
									<span><?php echo esc_html__( 'Hero-media', 'mobiele-winkel' ); ?></span>
								<?php endif; ?>
							</div>
							<div class="mw-preview-hero__copy">
								<p class="mw-preview-hero__title" data-mw-preview="hero_title"><?php echo esc_html( $options['hero_title'] ); ?></p>
								<p class="mw-preview-hero__text" data-mw-preview="hero_text"><?php echo esc_html( $options['hero_text'] ); ?></p>
								<span class="mw-preview-button" data-mw-preview="hero_cta"><?php echo esc_html( $options['hero_cta_label'] ); ?></span>
							</div>
						</div>
						<div class="mw-preview-brands" data-mw-preview="brands">
							<p class="mw-preview-section-title" data-mw-preview="brands_title"><?php echo esc_html( $options['brands_title'] ); ?></p>
							<div class="mw-preview-brand-row" data-mw-preview="brand_logos">
								<?php if ( empty( $brands ) ) : ?>
									<span class="mw-preview-placeholder"><?php echo esc_html__( 'Merkelogo\'s', 'mobiele-winkel' ); ?></span>
								<?php else : ?>
									<?php foreach ( $brands as $brand ) : ?>
										<span class="mw-preview-brand">
											<?php if ( $brand['image'] ) : ?>
												<?php echo wp_get_attachment_image( $brand['image'], 'thumbnail', false, array( 'alt' => '' ) ); ?>
											<?php else : ?>
												<?php echo esc_html( $brand['name'] ); ?>
											<?php endif; ?>
										</span>
									<?php endforeach; ?>
								<?php endif; ?>
							</div>
						</div>
						<div class="mw-preview-categories" data-mw-preview="categories">
							<p class="mw-preview-section-title"><?php echo esc_html__( 'Categorieën', 'mobiele-winkel' ); ?></p>
							<div class="mw-preview-category-row">
								<span></span><span></span><span></span><span></span>
							</div>
						</div>
						<div class="mw-preview-products" data-mw-preview="products">
							<div class="mw-preview-head">
								<span><?php echo esc_html__( 'Producten', 'mobiele-winkel' ); ?></span>
								<span><?php echo esc_html__( 'Alles', 'mobiele-winkel' ); ?></span>
							</div>
							<div class="mw-preview-grid">
								<?php for ( $i = 0; $i < 4; $i++ ) : ?>
									<div class="mw-preview-card">
										<div class="mw-preview-card__media"><?php echo esc_html__( 'Productfoto', 'mobiele-winkel' ); ?></div>
										<div class="mw-preview-card__body">
											<span><?php echo esc_html__( 'Productnaam', 'mobiele-winkel' ); ?></span>
											<strong><?php echo esc_html__( 'Prijs', 'mobiele-winkel' ); ?></strong>
										</div>
									</div>
								<?php endfor; ?>
							</div>
						</div>
						<div class="mw-preview-footer" data-mw-preview="footer">
							<strong data-mw-preview="tagline"><?php echo esc_html( $options['tagline'] ); ?></strong>
							<span data-mw-preview="footer_text"><?php echo esc_html( $options['footer_text'] ); ?></span>
						</div>
						<div class="mw-preview-sticky" data-mw-preview="sticky">
							<span><?php echo esc_html__( 'Winkelwagen 0', 'mobiele-winkel' ); ?></span>
							<span><?php echo esc_html__( 'Afrekenen', 'mobiele-winkel' ); ?></span>
						</div>
					</div>
				</div>
				<p class="mw-preview-note"><?php echo esc_html__( 'Voorbeeld met plaatsaanduidingen. Echte producten, prijzen en het site-logo verschijnen op de website.', 'mobiele-winkel' ); ?></p>
				<p class="mw-shortcode"><code>[mobiele_winkel]</code></p>
			</aside>
		</form>
	</div>

	<template id="mw-brand-template">
		<?php echo mw_brand_row_markup( '__i__', array( 'image' => 0, 'name' => '', 'url' => '' ) ); // Escaped per field. ?>
	</template>
	<?php
}

/**
 * Eén merkenrij in het beheer.
 *
 * @param int|string $index Rij-index.
 * @param array      $brand Merkgegevens.
 * @return string
 */
function mw_brand_row_markup( $index, $brand ) {
	$image = absint( $brand['image'] ?? 0 );
	$url   = $image ? wp_get_attachment_image_url( $image, 'thumbnail' ) : '';
	$name  = (string) ( $brand['name'] ?? '' );
	$link  = (string) ( $brand['url'] ?? '' );
	$key   = is_int( $index ) ? $index : '__i__';

	return '<div class="mw-brand-row">' .
		'<input type="hidden" name="mw[brands][' . esc_attr( $key ) . '][image]" value="' . absint( $image ) . '" data-mw-brand-image />' .
		'<span class="mw-brand-row__thumb" data-mw-brand-thumb>' . ( $url ? '<img src="' . esc_url( $url ) . '" alt="" />' : '<span>' . esc_html__( 'Geen logo', 'mobiele-winkel' ) . '</span>' ) . '</span>' .
		'<button type="button" class="button mw-brand-media">' . esc_html__( 'Logo kiezen', 'mobiele-winkel' ) . '</button>' .
		'<span class="mw-brand-row__fields">' .
			'<input type="text" name="mw[brands][' . esc_attr( $key ) . '][name]" value="' . esc_attr( $name ) . '" placeholder="' . esc_attr__( 'Merknaam', 'mobiele-winkel' ) . '" aria-label="' . esc_attr__( 'Merknaam', 'mobiele-winkel' ) . '" />' .
			'<input type="url" name="mw[brands][' . esc_attr( $key ) . '][url]" value="' . esc_attr( $link ) . '" placeholder="https://" aria-label="' . esc_attr__( 'Merklinks, optioneel', 'mobiele-winkel' ) . '" />' .
		'</span>' .
		'<span class="mw-brand-row__move">' .
			'<button type="button" class="button mw-brand-up" aria-label="' . esc_attr__( 'Merk omhoog', 'mobiele-winkel' ) . '">↑</button>' .
			'<button type="button" class="button mw-brand-down" aria-label="' . esc_attr__( 'Merk omlaag', 'mobiele-winkel' ) . '">↓</button>' .
		'</span>' .
		'<button type="button" class="button-link-delete mw-brand-remove">' . esc_html__( 'Verwijderen', 'mobiele-winkel' ) . '</button>' .
	'</div>';
}

/**
 * Eén categorieregel in het beheer.
 *
 * @param WP_Term $term   Categorie.
 * @param bool    $chosen Aangevinkt.
 * @return string
 */
function mw_category_row_markup( $term, $chosen ) {
	return '<div class="mw-category-row">' .
		'<input type="hidden" name="mw[category_order][]" value="' . esc_attr( $term->slug ) . '" />' .
		'<label><input type="checkbox" name="mw[categories][]" value="' . esc_attr( $term->slug ) . '" ' . checked( $chosen, true, false ) . ' /> ' . esc_html( $term->name ) . '</label>' .
		'<span class="mw-category-row__move">' .
			'<button type="button" class="button mw-category-up" aria-label="' . esc_attr( sprintf( __( '%s omhoog', 'mobiele-winkel' ), $term->name ) ) . '">↑</button>' .
			'<button type="button" class="button mw-category-down" aria-label="' . esc_attr( sprintf( __( '%s omlaag', 'mobiele-winkel' ), $term->name ) ) . '">↓</button>' .
		'</span>' .
	'</div>';
}
