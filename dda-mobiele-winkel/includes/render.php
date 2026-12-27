<?php
/**
 * De mobiele winkel aan de voorkant.
 *
 * @package MobieleWinkel
 */

defined( 'ABSPATH' ) || exit;

/**
 * Haal de producten voor de module op.
 *
 * @param array $options Instellingen.
 * @param int   $count   Aantal.
 * @param string $source Bron.
 * @param string $category Categorie-slug.
 * @return array{products:array,error:bool}
 */
function mw_query_products( $options, $count, $source, $category ) {
	if ( ! function_exists( 'wc_get_products' ) ) {
		return array(
			'products' => array(),
			'error'    => true,
		);
	}

	$args = array(
		'status'     => 'publish',
		'visibility' => 'catalog',
		'limit'      => $count,
		'orderby'    => 'date',
		'order'      => 'DESC',
	);

	if ( 'sale' === $source && function_exists( 'wc_get_product_ids_on_sale' ) ) {
		$args['include'] = wc_get_product_ids_on_sale() ?: array( 0 );
	} elseif ( 'featured' === $source ) {
		$args['include'] = wc_get_featured_product_ids() ?: array( 0 );
		$args['orderby'] = 'include';
	} elseif ( 'category' === $source && $category ) {
		$args['category'] = array( $category );
	}

	try {
		$products = wc_get_products( $args );
	} catch ( Throwable $error ) {
		return array(
			'products' => array(),
			'error'    => true,
		);
	}

	return array(
		'products' => is_array( $products ) ? $products : array(),
		'error'    => false,
	);
}

/**
 * Productkaart.
 *
 * @param WC_Product $product Product.
 * @param array      $options Instellingen.
 * @return string
 */
function mw_product_card( $product, $options ) {
	if ( ! $product instanceof WC_Product ) {
		return '';
	}

	$name      = $product->get_name();
	$permalink = $product->get_permalink();
	$image     = $product->get_image(
		'woocommerce_thumbnail',
		array(
			'loading' => 'lazy',
			'alt'     => '',
		)
	);
	$price     = $product->get_price_html();
	$on_sale   = $product->is_on_sale();

	$stock = '';
	if ( ! empty( $options['show_stock'] ) ) {
		$stock = $product->is_on_backorder( 1 )
			? __( 'Nabestelling mogelijk', 'mobiele-winkel' )
			: ( $product->is_in_stock() ? __( 'Op voorraad', 'mobiele-winkel' ) : __( 'Niet op voorraad', 'mobiele-winkel' ) );
	}

	$action = '';
	if ( ! empty( $options['show_add_to_cart'] ) ) {
		if ( $product->is_purchasable() && $product->is_in_stock() ) {
			$action = sprintf(
				'<a class="mw-add" href="%1$s" rel="nofollow" aria-label="%2$s">%3$s</a>',
				esc_url( $product->add_to_cart_url() ),
				esc_attr( sprintf( __( '%s in de winkelwagen', 'mobiele-winkel' ), $name ) ),
				esc_html( $product->add_to_cart_text() )
			);
		} else {
			$action = sprintf(
				'<a class="mw-add" href="%1$s">%2$s</a>',
				esc_url( $permalink ),
				esc_html__( 'Bekijk product', 'mobiele-winkel' )
			);
		}
	}

	return sprintf(
		'<li class="mw-product">' .
			'<a class="mw-product__media" href="%1$s" aria-label="%8$s">%2$s%3$s</a>' .
			'<div class="mw-product__body">' .
				'%4$s' .
				'<h3 class="mw-product__name"><a href="%1$s">%5$s</a></h3>' .
				'<p class="mw-product__price">%6$s</p>' .
				'%7$s' .
			'</div>' .
		'</li>',
		esc_url( $permalink ),
		$image, // Escaped by WooCommerce.
		$on_sale ? '<span class="mw-badge">' . esc_html__( 'Aanbieding', 'mobiele-winkel' ) . '</span>' : '',
		'' !== $stock ? '<p class="mw-product__stock">' . esc_html( $stock ) . '</p>' : '',
		esc_html( $name ),
		$price ? wp_kses_post( $price ) : esc_html__( 'Prijs op aanvraag', 'mobiele-winkel' ),
		$action ? '<div class="mw-product__action">' . $action . '</div>' : '',
		esc_attr( sprintf( __( 'Bekijk %s', 'mobiele-winkel' ), $name ) )
	);
}

/**
 * Merkenstrook.
 *
 * @param array $options Instellingen.
 * @return string
 */
function mw_brand_strip( $options ) {
	$rows = mw_brand_rows( $options['brands'] );
	if ( empty( $rows ) || empty( $options['show_brands'] ) ) {
		return '';
	}

	$items = '';
	foreach ( $rows as $row ) {
		$alt  = '';
		if ( '' === $row['name'] && $row['image'] ) {
			$alt = (string) get_post_meta( $row['image'], '_wp_attachment_image_alt', true );
			if ( '' === $alt ) {
				$alt = (string) get_the_title( $row['image'] );
			}
		}
		$logo = $row['image']
			? wp_get_attachment_image(
				$row['image'],
				'medium',
				false,
				array(
					'loading' => 'lazy',
					'alt'     => $alt,
					'class'   => 'mw-brand__logo',
				)
			)
			: '';
		if ( ! $logo && '' === $row['name'] ) {
			continue;
		}
		$inner = $logo;
		if ( '' !== $row['name'] ) {
			$inner .= '<span class="mw-brand__name">' . esc_html( $row['name'] ) . '</span>';
		}
		$label = '' === $row['name'] ? ( $alt ?: get_the_title( $row['image'] ) ) : '';
		$items .= $row['url']
			? '<li class="mw-brand"><a href="' . esc_url( $row['url'] ) . '"' . ( $label ? ' aria-label="' . esc_attr( $label ) . '"' : '' ) . '>' . $inner . '</a></li>'
			: '<li class="mw-brand"><span>' . $inner . '</span></li>';
	}

	if ( '' === $items ) {
		return '';
	}

	$title_id = wp_unique_id( 'mw-brands-title-' );

	return '<section class="mw-section mw-brands" aria-labelledby="' . esc_attr( $title_id ) . '">' .
		'<h2 class="mw-section__title" id="' . esc_attr( $title_id ) . '">' . esc_html( $options['brands_title'] ) . '</h2>' .
		'<ul class="mw-brand-grid">' . $items . '</ul>' .
		'</section>';
}

/**
 * Categorietegels.
 *
 * @param array $options Instellingen.
 * @return string
 */
function mw_category_tiles( $options ) {
	$terms = mw_selected_categories( $options['categories'] );
	if ( empty( $terms ) || empty( $options['show_categories'] ) ) {
		return '';
	}

	$items = '';
	foreach ( $terms as $term ) {
		$link = get_term_link( $term );
		if ( is_wp_error( $link ) ) {
			continue;
		}
		$image_id = absint( get_term_meta( $term->term_id, 'thumbnail_id', true ) );
		$image    = $image_id
			? wp_get_attachment_image( $image_id, 'medium', false, array( 'loading' => 'lazy', 'alt' => '' ) )
			: '';
		$items .= '<li class="mw-category">' .
			'<a href="' . esc_url( $link ) . '">' .
			( $image ? '<span class="mw-category__media">' . $image . '</span>' : '' ) .
			'<span class="mw-category__name">' . esc_html( $term->name ) . '</span>' .
			'</a></li>';
	}

	if ( '' === $items ) {
		return '';
	}

	$title_id = wp_unique_id( 'mw-categories-title-' );

	return '<section class="mw-section" aria-labelledby="' . esc_attr( $title_id ) . '">' .
		'<h2 class="mw-section__title" id="' . esc_attr( $title_id ) . '">' . esc_html__( 'Categorieën', 'mobiele-winkel' ) . '</h2>' .
		'<ul class="mw-category-grid">' . $items . '</ul>' .
		'</section>';
}

/**
 * Zoekpaneel. Het formulier werkt zonder JavaScript; de live resultaten
 * verschijnen in de lijst met een eigen statusregel.
 *
 * @param array  $options Instellingen.
 * @param string $shop_url Winkel-URL.
 * @return string
 */
function mw_search_panel( $options, $shop_url ) {
	if ( empty( $options['show_search'] ) ) {
		return '';
	}

	return '<div class="mw-search-wrap">' .
		'<form class="mw-search" role="search" method="get" action="' . esc_url( $shop_url ) . '">' .
			'<label class="mw-search__label">' . esc_html__( 'Zoek in de winkel', 'mobiele-winkel' ) . '</label>' .
			'<div class="mw-search__row">' .
				'<input class="mw-search__input" type="search" name="s" autocomplete="off" enterkeyhint="search" aria-label="' . esc_attr__( 'Zoek in de winkel', 'mobiele-winkel' ) . '" placeholder="' . esc_attr__( 'Productnaam of merk', 'mobiele-winkel' ) . '" />' .
				'<input type="hidden" name="post_type" value="product" />' .
				'<button class="mw-search__submit" type="submit">' . esc_html__( 'Zoek', 'mobiele-winkel' ) . '</button>' .
			'</div>' .
		'</form>' .
		'<div class="mw-search__status" role="status" aria-live="polite"></div>' .
		'<ul class="mw-search__results"></ul>' .
	'</div>';
}

/**
 * Melding voor desktopbezoekers van een pagina die alleen voor mobiel is.
 *
 * @param array $options Huidige instellingen.
 * @return string
 */
function mw_mobile_only_notice( $options ) {
	$title_id = wp_unique_id( 'mw-notice-title-' );

	return '<section class="mw-shop mw-shop--notice" style="' . esc_attr( mw_style_variables( $options ) ) . '" aria-labelledby="' . esc_attr( $title_id ) . '">' .
		'<div class="mw-shell">' .
			'<div class="mw-desktop-note">' .
				'<h2 class="mw-desktop-note__title" id="' . esc_attr( $title_id ) . '">' . esc_html__( 'Deze pagina is alleen voor mobiel', 'mobiele-winkel' ) . '</h2>' .
				'<p>' . esc_html__( 'Open de mobiele winkel op je telefoon of tablet.', 'mobiele-winkel' ) . '</p>' .
			'</div>' .
		'</div>' .
	'</section>';
}

/**
 * De shortcode.
 *
 * @param array $atts Shortcode-attributen.
 * @return string
 */
function mw_shortcode( $atts ) {
	$options = mw_options();
	if ( empty( $options['enabled'] ) ) {
		return '';
	}

	$atts = shortcode_atts(
		array(
			'categorie'     => '',
			'aantal'        => 0,
			'bron'          => '',
			'titel'         => '',
			'klasse'        => '',
			'alleen_mobiel' => '0',
		),
		$atts,
		'mobiele_winkel'
	);

	mw_enqueue_assets();

	$mobile_only = mw_truthy( $atts['alleen_mobiel'] );
	$admin_view  = current_user_can( 'manage_woocommerce' );
	if ( $mobile_only && ! wp_is_mobile() && ! $admin_view ) {
		return mw_mobile_only_notice( $options );
	}

	$count      = $atts['aantal'] ? mw_clamp_int( $atts['aantal'], $options['product_count'], 1, 24 ) : absint( $options['product_count'] );
	$has_cat    = '' !== $atts['categorie'];
	$source     = array_key_exists( $atts['bron'], mw_product_sources() ) ? $atts['bron'] : ( $has_cat ? 'category' : $options['product_source'] );
	$category   = $has_cat ? sanitize_title( $atts['categorie'] ) : $options['product_category'];
	if ( $category && ( ! taxonomy_exists( 'product_cat' ) || ! term_exists( $category, 'product_cat' ) ) ) {
		$category = '';
	}
	if ( 'category' === $source && ! $category ) {
		$source = 'new';
	}

	$shop_url  = function_exists( 'wc_get_page_permalink' ) ? wc_get_page_permalink( 'shop' ) : home_url( '/' );
	$cart_url  = function_exists( 'wc_get_cart_url' ) ? wc_get_cart_url() : $shop_url;
	$checkout  = function_exists( 'wc_get_checkout_url' ) ? wc_get_checkout_url() : $cart_url;
	$cart      = function_exists( 'WC' ) && WC()->cart ? WC()->cart : null;
	$cart_count = $cart ? (int) $cart->get_cart_contents_count() : 0;
	$cart_total = $cart && $cart->get_cart_contents_count() > 0 ? $cart->get_cart_subtotal() : '';
	$shop_name  = $options['shop_title'] ? $options['shop_title'] : get_bloginfo( 'name' );

	$classes = array( 'mw-shop' );
	if ( 'full' === $options['width_mode'] ) {
		$classes[] = 'mw-shop--full';
	}
	if ( ! empty( $options['hide_desktop'] ) || ( $mobile_only && ! $admin_view ) ) {
		$classes[] = 'mw-shop--mobile-only';
	}
	if ( ! empty( $options['motion'] ) ) {
		$classes[] = 'mw-shop--motion';
	}
	if ( ! empty( $options['show_sticky_cart'] ) ) {
		$classes[] = 'mw-shop--bar';
	}
	if ( $atts['klasse'] ) {
		$classes[] = sanitize_html_class( $atts['klasse'] );
	}

	$logo_id = absint( $options['logo_id'] );
	if ( ! $logo_id ) {
		$logo_id = absint( get_theme_mod( 'custom_logo' ) );
	}
	$logo = $logo_id ? wp_get_attachment_image( $logo_id, 'medium', false, array( 'class' => 'mw-logo__image', 'alt' => $shop_name ) ) : '';

	$hero_image = mw_media_url( $options['hero_id'], 'large', mw_media_url( $options['hero_poster_id'], 'large' ) );
	$hero_video = absint( $options['hero_video_id'] ) ? wp_get_attachment_url( $options['hero_video_id'] ) : '';
	$poster     = mw_media_url( $options['hero_poster_id'], 'large' );

	$title = $atts['titel'] ? sanitize_text_field( $atts['titel'] ) : ( $options['shop_title'] ? $options['shop_title'] : $shop_name );

	$hero_cta_url = $options['hero_cta_url'] ? $options['hero_cta_url'] : $shop_url;
	$announcement_url = $options['announcement_url'];

	$title_id    = wp_unique_id( 'mw-shop-title-' );
	$products_id = wp_unique_id( 'mw-products-title-' );

	$products = array();
	$error    = false;
	if ( ! empty( $options['show_products'] ) ) {
		$result   = mw_query_products( $options, $count, $source, $category );
		$products = $result['products'];
		$error    = $result['error'];
	}

	ob_start();
	?>
	<section class="<?php echo esc_attr( implode( ' ', $classes ) ); ?>" style="<?php echo esc_attr( mw_style_variables( $options ) ); ?>" aria-labelledby="<?php echo esc_attr( $title_id ); ?>">
		<div class="mw-shell">

			<?php if ( ! empty( $options['show_announcement'] ) && '' !== $options['announcement'] ) : ?>
				<p class="mw-announcement">
					<?php if ( $announcement_url ) : ?>
						<a href="<?php echo esc_url( $announcement_url ); ?>"><?php echo esc_html( $options['announcement'] ); ?></a>
					<?php else : ?>
						<?php echo esc_html( $options['announcement'] ); ?>
					<?php endif; ?>
				</p>
			<?php endif; ?>

			<header class="mw-header">
				<a class="mw-logo" href="<?php echo esc_url( $shop_url ); ?>">
					<?php if ( $logo ) : ?>
						<?php echo $logo; // Escaped by WordPress. ?>
					<?php else : ?>
						<span class="mw-logo__text"><?php echo esc_html( $shop_name ); ?></span>
					<?php endif; ?>
				</a>

				<div class="mw-header__actions">
					<?php if ( ! empty( $options['show_search'] ) ) : ?>
						<details class="mw-disclosure">
							<summary class="mw-icon-button">
								<span class="screen-reader-text"><?php echo esc_html__( 'Zoeken', 'mobiele-winkel' ); ?></span>
								<svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" focusable="false"><circle cx="10.5" cy="10.5" r="6.5" fill="none" stroke="currentColor" stroke-width="2"/><line x1="15.5" y1="15.5" x2="20" y2="20" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>
							</summary>
							<?php echo mw_search_panel( $options, $shop_url ); // Escaped per field. ?>
						</details>
					<?php endif; ?>
					<a class="mw-cart" href="<?php echo esc_url( $cart_url ); ?>">
						<span class="screen-reader-text"><?php echo esc_html__( 'Winkelwagen', 'mobiele-winkel' ); ?></span>
						<svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" focusable="false"><path d="M3 4h2l2.2 10.2a2 2 0 0 0 2 1.6h7.6a2 2 0 0 0 2-1.6L20 7H6.2" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/><circle cx="9.5" cy="20" r="1.3" fill="currentColor"/><circle cx="17.5" cy="20" r="1.3" fill="currentColor"/></svg>
						<span class="mw-cart-count"><?php echo absint( $cart_count ); ?></span>
					</a>
				</div>
			</header>

			<div class="mw-main">
				<h2 class="screen-reader-text" id="<?php echo esc_attr( $title_id ); ?>"><?php echo esc_html( $title ); ?></h2>

				<?php if ( ! empty( $options['show_hero'] ) ) : ?>
					<div class="mw-hero">
						<?php if ( $hero_video ) : ?>
							<video class="mw-hero__media" controls playsinline preload="metadata"<?php echo $poster ? ' poster="' . esc_url( $poster ) . '"' : ''; ?>>
								<source src="<?php echo esc_url( $hero_video ); ?>" />
								<?php echo esc_html__( 'Je browser kan deze video niet afspelen.', 'mobiele-winkel' ); ?>
							</video>
						<?php elseif ( $hero_image ) : ?>
							<img class="mw-hero__media" src="<?php echo esc_url( $hero_image ); ?>" alt="" width="860" height="480" loading="eager" />
						<?php endif; ?>

						<div class="mw-hero__copy">
							<?php if ( $options['hero_title'] ) : ?>
								<p class="mw-hero__title"><?php echo esc_html( $options['hero_title'] ); ?></p>
							<?php endif; ?>
							<?php if ( $options['hero_text'] ) : ?>
								<p class="mw-hero__text"><?php echo esc_html( $options['hero_text'] ); ?></p>
							<?php endif; ?>
							<?php if ( $options['hero_cta_label'] ) : ?>
								<a class="mw-button" href="<?php echo esc_url( $hero_cta_url ); ?>"><?php echo esc_html( $options['hero_cta_label'] ); ?></a>
							<?php endif; ?>
						</div>
					</div>
				<?php endif; ?>

				<?php echo mw_brand_strip( $options ); // Escaped per field. ?>
				<?php echo mw_category_tiles( $options ); // Escaped per field. ?>

				<?php if ( ! empty( $options['show_products'] ) ) : ?>
					<section class="mw-section" aria-labelledby="<?php echo esc_attr( $products_id ); ?>">
						<div class="mw-section__head">
							<h2 class="mw-section__title" id="<?php echo esc_attr( $products_id ); ?>"><?php echo esc_html( mw_products_heading( $source, $category ) ); ?></h2>
							<a class="mw-section__link" href="<?php echo esc_url( $shop_url ); ?>"><?php echo esc_html__( 'Alles', 'mobiele-winkel' ); ?></a>
						</div>

						<?php if ( $error ) : ?>
							<p class="mw-message" role="alert"><?php echo esc_html__( 'De producten konden niet worden geladen.', 'mobiele-winkel' ); ?> <a href="<?php echo esc_url( $shop_url ); ?>"><?php echo esc_html__( 'Open de winkel', 'mobiele-winkel' ); ?></a>.</p>
						<?php elseif ( empty( $products ) ) : ?>
							<p class="mw-message"><?php echo esc_html__( 'Er zijn nu geen producten in deze selectie.', 'mobiele-winkel' ); ?> <a href="<?php echo esc_url( $shop_url ); ?>"><?php echo esc_html__( 'Bekijk het hele assortiment', 'mobiele-winkel' ); ?></a>.</p>
						<?php else : ?>
							<ul class="mw-products">
								<?php foreach ( $products as $product ) : ?>
									<?php echo mw_product_card( $product, $options ); // Escaped per field. ?>
								<?php endforeach; ?>
							</ul>
						<?php endif; ?>
					</section>
				<?php endif; ?>
			</div>

			<?php if ( ! empty( $options['show_footer'] ) && ( $options['footer_text'] || $options['tagline'] ) ) : ?>
				<footer class="mw-footer">
					<?php if ( $options['tagline'] ) : ?>
						<p class="mw-footer__tagline"><?php echo esc_html( $options['tagline'] ); ?></p>
					<?php endif; ?>
					<?php if ( $options['footer_text'] ) : ?>
						<p><?php echo esc_html( $options['footer_text'] ); ?></p>
					<?php endif; ?>
				</footer>
			<?php endif; ?>

			<?php if ( ! empty( $options['show_sticky_cart'] ) ) : ?>
				<div class="mw-sticky">
					<a class="mw-sticky__cart" href="<?php echo esc_url( $cart_url ); ?>">
						<span><?php echo esc_html__( 'Winkelwagen', 'mobiele-winkel' ); ?> <span class="mw-cart-count"><?php echo absint( $cart_count ); ?></span></span>
						<span class="mw-cart-total"><?php echo wp_kses_post( $cart_total ); ?></span>
					</a>
					<?php if ( $cart_count > 0 ) : ?>
						<a class="mw-sticky__checkout" href="<?php echo esc_url( $checkout ); ?>"><?php echo esc_html__( 'Afrekenen', 'mobiele-winkel' ); ?></a>
					<?php endif; ?>
				</div>
			<?php endif; ?>

		</div>
	</section>
	<?php
	return (string) ob_get_clean();
}
add_shortcode( 'mobiele_winkel', 'mw_shortcode' );

/**
 * Kop boven het productraster.
 *
 * @param string $source   Bron.
 * @param string $category Categorie-slug.
 * @return string
 */
function mw_products_heading( $source, $category ) {
	if ( 'sale' === $source ) {
		return __( 'Aanbiedingen', 'mobiele-winkel' );
	}
	if ( 'featured' === $source ) {
		return __( 'Aanbevolen', 'mobiele-winkel' );
	}
	if ( 'category' === $source && $category ) {
		$term = get_term_by( 'slug', $category, 'product_cat' );
		if ( $term && ! is_wp_error( $term ) ) {
			return $term->name;
		}
	}
	return __( 'Nieuw in de winkel', 'mobiele-winkel' );
}
