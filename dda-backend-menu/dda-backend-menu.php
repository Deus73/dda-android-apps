<?php
/**
 * Plugin Name: DDA - Backend Menu
 * Description: Groepeert de beheerschermen van de winkel onder het menu Digital Dope Advisors. Inclusief overzichtspagina en gegroepeerde plugins op de plugins-pagina.
 * Version: 1.3.0
 * Author: Deus Dust, Digital Dope Advisors
 * Author URI: https://www.DigitalDopeAdvisors.com
 * Plugin URI: https://github.com/Deus73
 */
defined( 'ABSPATH' ) || exit;

function dda_menu_groepen() {
	return array(
		'webshop'      => array(
			'title' => 'Webshop',
			'items' => array(
				array( 'woocommerce', 'sluis-presentatie' ),
				array( 'woocommerce', 'wc-sbo-settings' ),
				array( 'woocommerce', 'woo-floating-menu' ),
				array( 'woocommerce', 'woo-header-link' ),
				array( 'woocommerce', 'gss-password-gate' ),
				array( 'options-general.php', 'wag-settings' ),
			),
		),
		'content'      => array(
			'title' => 'Content & tools',
			'items' => array(
				array( 'top', 'gss-foto-galerij' ),
				array( 'woocommerce', 'dhk-onze-locatie' ),
				array( 'options-general.php', 'dhk-helder-eerlijk' ),
				array( 'themes.php', 'thema-editor-archive' ),
				array( 'woocommerce', 'growset-configurator' ),
				array( 'tools.php', 'gss-logo-keuring' ),
				array( 'tools.php', 'dda-honeypot' ),
			),
		),
		'klanten'      => array(
			'title' => 'Klanten & advies',
			'items' => array(
				array( 'top', 'google-review-site' ),
				array( 'top', 'bobby' ),
			),
		),
		'dynamic-qr'   => array(
			'title' => 'Dynamic QR',
			'items' => array(
				array( 'top', 'dda_dqr' ),
			),
		),
		'bestellijst' => array(
			'title' => 'Bestellijst',
			'items' => array(
				array( 'woocommerce', 'dda-bestellijst-order' ),
			),
		),
		'marketing' => array(
			'title' => 'Marketing',
			'items' => array(
				array( 'woocommerce', 'growshopsluis-product-badges' ),
			),
		),
	);
}

function dda_menu_groepeer() {
	global $menu, $submenu, $_registered_pages;

	add_menu_page( 'Digital Dope Advisors', 'Digital Dope Advisors', 'manage_options', 'dda-menu', 'dda_menu_overzicht', 'dashicons-admin-generic', 58 );
	add_menu_page( 'Verborgen', 'Verborgen', 'manage_options', 'dda-verborgen', '__return_null', 'dashicons-admin-generic', 59 );

	$GLOBALS['dda_hub'] = array();
	$paren = array();
	$verborgen = array();

	foreach ( dda_menu_groepen() as $groep_slug => $groep ) {
		add_submenu_page( 'dda-menu', $groep['title'], $groep['title'], 'manage_options', 'dda-' . $groep_slug, 'dda_menu_hub' );
		$GLOBALS['dda_hub'][ $groep_slug ] = array( 'title' => $groep['title'], 'items' => array() );

		foreach ( $groep['items'] as $bron ) {
			list( $parent, $item ) = $bron;

			if ( 'top' === $parent ) {
				foreach ( $menu as $index => $m ) {
					if ( isset( $m[2] ) && $m[2] === $item ) {
						$GLOBALS['dda_hub'][ $groep_slug ]['items'][] = array( wp_strip_all_tags( $m[0] ), $item );
						$paren[] = array( 'toplevel_page_' . $item, $item );
						$verborgen[] = array( wp_strip_all_tags( $m[0] ), $m[1], $item, $m[3] ?? $m[0] );
						unset( $menu[ $index ] );
						break;
					}
				}
				if ( ! empty( $submenu[ $item ] ) ) {
					foreach ( $submenu[ $item ] as $child ) {
						if ( $child[2] === $item ) {
							continue;
						}
						$GLOBALS['dda_hub'][ $groep_slug ]['items'][] = array( wp_strip_all_tags( $child[0] ), $child[2] );
						$paren[] = array( get_plugin_page_hookname( $child[2], $item ), $child[2] );
						$verborgen[] = $child;
					}
					unset( $submenu[ $item ] );
				}
				continue;
			}

			if ( empty( $submenu[ $parent ] ) ) {
				continue;
			}
			foreach ( $submenu[ $parent ] as $index => $child ) {
				if ( isset( $child[2] ) && $child[2] === $item ) {
					$GLOBALS['dda_hub'][ $groep_slug ]['items'][] = array( wp_strip_all_tags( $child[0] ), $item );
					$paren[] = array( get_plugin_page_hookname( $item, $parent ), $item );
					$verborgen[] = $child;
					unset( $submenu[ $parent ][ $index ] );
					break;
				}
			}
		}
	}

	$submenu['dda-verborgen'] = $verborgen;

	foreach ( $paren as $pair ) {
		list( $oud, $slug ) = $pair;
		$nieuw = get_plugin_page_hookname( $slug, 'dda-verborgen' );
		// Een oorspronkelijk hoofdmenu behoudt dezelfde WordPress-paginahook.
		// Opnieuw doorsturen naar diezelfde hook veroorzaakt eindeloze recursie.
		if ( $nieuw === $oud ) {
			continue;
		}
		$_registered_pages[ $nieuw ] = true;
		add_action( $nieuw, static function () use ( $oud ) {
			do_action( $oud );
		} );
	}

	if ( ! empty( $submenu['woocommerce'] ) ) {
		foreach ( $submenu['woocommerce'] as $index => $child ) {
			if ( isset( $child[2] ) && $child[2] === 'google-review-site-woocommerce' ) {
				unset( $submenu['woocommerce'][ $index ] );
			}
		}
	}

}
add_action( 'admin_menu', 'dda_menu_groepeer', 999 );

function dda_menu_versies() {
	return array(
		'sluis-presentatie'            => '1.0.0',
		'wc-sbo-settings'              => '1.5.3',
		'wcpdfc'                       => '1.8.3',
		'growshopsluis-product-badges' => '1.2.1',
		'woo-floating-menu'            => '1.3.2',
		'woo-header-link'              => '2.0.0',
		'gss-password-gate'            => '1.0.0',
		'wag-settings'                 => '1.2.5',
		'gss-foto-galerij'             => '2.1.6',
		'gss-merken-logos'             => '2.1.6',
		'dhk-onze-locatie'             => '1.1.0',
		'dhk-helder-eerlijk'           => '2.0.0',
		'thema-editor-archive'         => '1.7.7',
		'google-review-site'           => '1.4.4',
		'bobby'                        => '2.0.17',
		'bobby-knowledge'              => '2.0.17',
		'dda_dqr'                      => '1.2.5',
		'dda_dqr_form'                 => '1.2.5',
		'dda_dqr_settings'             => '1.2.5',
		'dda_dqr_stats'                => '1.2.5',
		'dda_dqr_import'               => '1.2.5',
		'dda_dqr_health'               => '1.2.5',
		'growset-configurator'         => '3.8.145',
		'dda-whiteboard'               => '1.1.2',
		'dda-bestellijst-order'       => '1.2.7',
	);
}

function dda_menu_versie_tekst( $slug ) {
	$versies = dda_menu_versies();
	return isset( $versies[ $slug ] ) ? ' <span class="dda-versie">v' . esc_html( $versies[ $slug ] ) . '</span>' : '';
}

function dda_menu_icoon( $slug ) {
	$iconen = array(
		'sluis-presentatie'            => 'dashicons-store',
		'wc-sbo-settings'              => 'dashicons-money-alt',
		'wcpdfc'                       => 'dashicons-pdf',
		'growshopsluis-product-badges' => 'dashicons-awards',
		'woo-floating-menu'            => 'dashicons-menu-alt3',
		'woo-header-link'              => 'dashicons-admin-links',
		'gss-password-gate'            => 'dashicons-lock',
		'wag-settings'                 => 'dashicons-format-video',
		'gss-foto-galerij'             => 'dashicons-format-gallery',
		'dhk-onze-locatie'             => 'dashicons-location-alt',
		'dhk-helder-eerlijk'           => 'dashicons-yes-alt',
		'thema-editor-archive'         => 'dashicons-admin-appearance',
		'google-review-site'           => 'dashicons-star-filled',
		'bobby'                        => 'dashicons-format-chat',
		'dda_dqr'                      => 'dashicons-screenoptions',
		'growset-configurator'         => 'dashicons-admin-tools',
		'gss-logo-keuring'             => 'dashicons-images-alt2',
		'dda-whiteboard'               => 'dashicons-edit-large',
		'dda-webshop-beheer'           => 'dashicons-cart',
		'dda-bestellijst-order'       => 'dashicons-list-view',
	);
	return isset( $iconen[ $slug ] ) ? $iconen[ $slug ] : 'dashicons-admin-plugins';
}

function dda_menu_module_naam( $slug, $fallback ) {
	$namen = array(
		'bobby' => 'Bobby 2.0',
	);
	return isset( $namen[ $slug ] ) ? $namen[ $slug ] : $fallback;
}

function dda_menu_overzicht() {
	$logo_url = content_url( '/mu-plugins/dda-assets/dda-logo-clean-360.png' );
	echo '<div class="wrap dda-dashboard">';
	echo '<div class="dda-kop"><div><h1>Digital Dope Advisors</h1><p>Alle maatwerkmodules van de webshop in één overzicht, gegroepeerd per onderdeel.</p></div><img class="dda-logo" src="' . esc_url( $logo_url ) . '" alt="Digital Dope Advisors"></div>';

	$versies = dda_menu_versies();

	// Groepen op alfabet sorteren.
	$groepen = $GLOBALS['dda_hub'];
	uasort( $groepen, static function ( $a, $b ) {
		return strcasecmp( $a['title'] ?? '', $b['title'] ?? '' );
	} );

	$groep_kleuren = array(
		'webshop'      => '#3249bd',
		'content'      => '#8a3fc1',
		'klanten'      => '#d5266c',
		'dynamic-qr'   => '#15857b',
		'bestellijst'  => '#2271b1',
		'marketing'    => '#16803c',
	);

	foreach ( $groepen as $groep_slug => $groep ) {
		if ( empty( $groep['items'] ) ) { continue; }
		$kleur = isset( $groep_kleuren[ $groep_slug ] ) ? $groep_kleuren[ $groep_slug ] : '#4257c7';
		echo '<section class="dda-groep-blok" style="--dda-card:' . esc_attr( $kleur ) . '">';
		echo '<header class="dda-groep-kop"><h2>' . esc_html( $groep['title'] ) . '</h2></header>';
		echo '<div class="dda-collage dda-collage--groep">';
		foreach ( $groep['items'] as $item ) {
			$slug = sanitize_key( $item[1] );
			if ( 'bobby-knowledge' === $slug ) { continue; }
			$href = admin_url( 'admin.php?page=' . $item[1] );
			$label = dda_menu_module_naam( $slug, $item[0] );
			$icoon = dda_menu_icoon( $slug );
			$versie = isset( $versies[ $slug ] ) ? ' <span class="dda-versie">v' . esc_html( $versies[ $slug ] ) . '</span>' : '';
			echo '<a class="dda-module dda-module--groep" style="--dda-card:' . esc_attr( $kleur ) . '" href="' . esc_url( $href ) . '">';
			echo '<span class="dda-module-glow" aria-hidden="true"></span>';
			echo '<span class="dda-module-icon dashicons ' . esc_attr( $icoon ) . '" aria-hidden="true"></span>';
			echo '<span class="dda-module-copy"><small>' . esc_html( $groep['title'] ) . '</small><strong>' . esc_html( $label ) . '</strong></span>';
			echo $versie;
			echo '<span class="dda-module-arrow dashicons dashicons-arrow-right-alt2" aria-hidden="true"></span>';
			echo '</a>';
		}
		// PDF-catalogus onderdelen (handmatig, zodat ze altijd zichtbaar zijn).
		if ( 'marketing' === $groep_slug ) {
			$pdf_items = array(
				array( 'PDF Catalogus', 'dashicons-book-alt', 'wcpdfc' ),
				array( 'PDF Prijskaarten', 'dashicons-tag', 'wcpdfc-cards' ),
				array( 'Setposter PDF', 'dashicons-format-image', 'wcpdfc-poster-exact' ),
				array( 'Setposter template', 'dashicons-edit', 'wcpdfc-poster-editor' ),
			);
			foreach ( $pdf_items as $pi ) {
				$label = $pi[0]; $icoon = $pi[1]; $slug = $pi[2];
				$href = admin_url( 'admin.php?page=' . $slug );
				echo '<a class="dda-module dda-module--groep" style="--dda-card:' . esc_attr( $kleur ) . '" href="' . esc_url( $href ) . '">';
				echo '<span class="dda-module-glow" aria-hidden="true"></span>';
				echo '<span class="dda-module-icon dashicons ' . esc_attr( $icoon ) . '" aria-hidden="true"></span>';
				echo '<span class="dda-module-copy"><small>Marketing</small><strong>' . esc_html( $label ) . '</strong></span>';
				echo '<span class="dda-module-arrow dashicons dashicons-arrow-right-alt2" aria-hidden="true"></span>';
				echo '</a>';
			}
		}
		echo '</div></section>';
	}

	// Geïnstalleerde plugins (apart, ingeklapt).
	if ( ! function_exists( 'get_plugins' ) ) {
		require_once ABSPATH . 'wp-admin/includes/plugin.php';
	}
	$all_plugins = get_plugins();
	$active_count = 0;
	$inactive_list = array();
	foreach ( $all_plugins as $file => $data ) {
		if ( is_plugin_active( $file ) || is_plugin_active_for_network( $file ) ) {
			$active_count++;
		} else {
			$inactive_list[] = array( 'name' => wp_strip_all_tags( html_entity_decode( $data['Name'], ENT_QUOTES, 'UTF-8' ) ), 'version' => (string) $data['Version'] );
		}
	}
	echo '<details class="dda-plugins-details">';
	echo '<summary class="dda-plugins-summary">Geïnstalleerde plugins (' . count( $all_plugins ) . ') — ' . $active_count . ' actief · ' . count( $inactive_list ) . ' uitgeschakeld</summary>';
	echo '<div class="dda-plugins-body">';
	echo '<p class="dda-plugins-intro">Status en versies worden bij het openen van deze pagina uit WordPress gelezen.</p>';
	if ( $inactive_list ) {
		echo '<p class="dda-plugins-sub">Uitgeschakelde plugins:</p>';
		echo '<div class="dda-plugins-inactive-list">';
		foreach ( $inactive_list as $ip ) {
			echo '<span class="dda-plugins-inactive-item">' . esc_html( $ip['name'] ) . ' <small>v' . esc_html( $ip['version'] ) . '</small> <span class="dda-plugins-state">Uitgeschakeld</span></span>';
		}
		echo '</div>';
	}
	echo '<details class="dda-plugins-all"><summary>Alle plugins en actuele versies (' . count( $all_plugins ) . ')</summary>';
	echo '<table class="dda-plugins-table"><thead><tr><th>Plugin</th><th>Versie</th><th>Status</th></tr></thead><tbody>';
	foreach ( $all_plugins as $file => $data ) {
		$name = wp_strip_all_tags( html_entity_decode( $data['Name'], ENT_QUOTES, 'UTF-8' ) );
		$ver = (string) $data['Version'];
		$active = is_plugin_active( $file ) || is_plugin_active_for_network( $file );
		echo '<tr' . ( $active ? '' : ' class="is-inactive"' ) . '><td>' . esc_html( $name ) . '</td><td>v' . esc_html( $ver ) . '</td><td>' . ( $active ? 'Actief' : 'Uitgeschakeld' ) . '</td></tr>';
	}
	echo '</tbody></table></details>';
	echo '</div></details>';

	// Admin Whiteboard onderaan, ingeklapt.
	echo '<details class="dda-whiteboard-details">';
	echo '<summary class="dda-whiteboard-summary"><small>Samenwerking</small><h2>Admin Whiteboard</h2></summary>';
	echo '<div class="dda-whiteboard-body">';
	if ( has_action( 'dhk_admin_whiteboard_render' ) ) {
		do_action( 'dhk_admin_whiteboard_render' );
	} else {
		echo '<p>De Admin Whiteboard-module is niet actief.</p>';
	}
	echo '</div></details>';

	echo '</div>';
}


function dda_menu_hub() {
	$page = isset( $_GET['page'] ) ? sanitize_key( wp_unslash( $_GET['page'] ) ) : '';
	$slug = str_replace( 'dda-', '', $page );
	$groep = $GLOBALS['dda_hub'][ $slug ] ?? array( 'title' => '', 'items' => array() );
	echo '<div class="wrap"><h1>' . esc_html( $groep['title'] ) . '</h1><ul>';
	foreach ( $groep['items'] as $item ) {
		if ( 'bobby-knowledge' === sanitize_key( $item[1] ) ) {
			continue;
		}
		if ( 'bobby' === sanitize_key( $item[1] ) ) {
			echo '<li><a href="' . esc_url( admin_url( 'admin.php?page=bobby' ) ) . '">Bobby 2.0</a></li>';
			echo '<li><a href="' . esc_url( admin_url( 'admin.php?page=bobby-knowledge' ) ) . '">Kennisbanken</a></li>';
			continue;
		}
		echo '<li><a href="' . esc_url( admin_url( 'admin.php?page=' . $item[1] ) ) . '">' . esc_html( dda_menu_module_naam( sanitize_key( $item[1] ), $item[0] ) ) . '</a></li>';
	}
	echo '</ul>';

	// Dashboard-widget van de bestellijst aan/uit zetten.
	if ( 'bestellijst' === $slug && function_exists( 'dda_bestellijst_dashboard_enabled' ) ) {
		$enabled = dda_bestellijst_dashboard_enabled();
		echo '<section style="margin-top:24px;padding:16px;border:1px solid #dcdcde;border-radius:8px;background:#fff;max-width:520px;">';
		echo '<h2 style="margin-top:0;font-size:16px;">Dashboard-widget</h2>';
		echo '<p style="color:#50575e;font-size:13px;">Zet de Bestellijst-widget op het WordPress-dashboard aan of uit.</p>';
		echo '<form method="post" action="' . esc_url( admin_url( 'admin-post.php' ) ) . '">';
		wp_nonce_field( 'dda_bestellijst_toggle_dashboard' );
		echo '<input type="hidden" name="action" value="dda_bestellijst_toggle_dashboard">';
		echo '<label style="display:inline-flex;align-items:center;gap:8px;font-size:14px;"><input type="checkbox" name="enabled" value="1"' . checked( $enabled, true, false ) . '> Bestellijst tonen op het dashboard</label>';
		echo '<div style="margin-top:12px;"><button type="submit" class="button button-primary">Opslaan</button></div>';
		echo '</form></section>';
	}

	echo '</div>';
}

function dda_menu_verberg() {
	echo '<style>
	#toplevel_page_dda-verborgen{display:none}
	.dda-dashboard{--dda-blue:#2937a8;--dda-purple:#8648d4;--dda-pink:#d61f69;max-width:1440px}
	.dda-kop{display:flex;align-items:center;justify-content:space-between;gap:32px;min-height:110px;padding:16px 22px;margin:18px 0;border:1px solid #d9dce8;border-radius:18px;background:linear-gradient(135deg,#fff 0%,#f4f0ff 56%,#fff0f6 100%);box-shadow:0 12px 34px rgba(37,31,84,.08);overflow:hidden}
	.dda-kop h1{margin:0;font-size:30px;line-height:1.15;background:linear-gradient(90deg,var(--dda-blue),var(--dda-purple),var(--dda-pink));-webkit-background-clip:text;background-clip:text;color:transparent}
	.dda-kop p{margin:8px 0 0;color:#5d6070;font-size:14px}
	.dda-logo{display:block;width:360px;max-width:42%;height:auto;object-fit:contain;filter:drop-shadow(0 8px 12px rgba(47,35,122,.14))}
	.dda-collage{display:grid;grid-template-columns:repeat(12,minmax(0,1fr));grid-auto-flow:dense;gap:16px;margin:18px 0 32px}
	.dda-module{--dda-card:#4257c7;position:relative;isolation:isolate;display:flex;align-items:center;gap:15px;grid-column:span 3;min-height:118px;padding:18px;border:1px solid color-mix(in srgb,var(--dda-card) 28%,#dcdfe8);border-radius:18px;background:linear-gradient(145deg,#fff 25%,color-mix(in srgb,var(--dda-card) 9%,#fff));box-shadow:0 8px 22px rgba(31,35,60,.08);color:#202332;text-decoration:none;overflow:hidden;transition:transform .2s ease,box-shadow .2s ease,border-color .2s ease}
	.dda-module:nth-child(7n+1),.dda-module:nth-child(7n+5){grid-column:span 4}
	.dda-module:nth-child(7n+2){grid-column:span 5}
	.dda-collage .dda-module--qr-suite{grid-column:span 6}
	.dda-collage .dda-module--webshop-suite{grid-column:span 6}
	.dda-collage .dda-module--content-suite{grid-column:span 6}
	.dda-collage .dda-module--configurator-suite{grid-column:span 6}
	.dda-module:hover,.dda-module:focus{color:#151827;transform:translateY(-4px);border-color:var(--dda-card);box-shadow:0 16px 32px color-mix(in srgb,var(--dda-card) 20%,transparent)}
	.dda-module:focus-visible{outline:3px solid color-mix(in srgb,var(--dda-card) 42%,transparent);outline-offset:2px}
	.dda-module--webshop{--dda-card:#3249bd}.dda-module--content{--dda-card:#8a3fc1}.dda-module--klanten{--dda-card:#d5266c}.dda-module--dynamic-qr{--dda-card:#15857b}.dda-module--configurator{--dda-card:#dc681d}.dda-module--whiteboard{--dda-card:#bd8717}
	.dda-module-glow{position:absolute;z-index:-1;width:130px;height:130px;right:-48px;top:-58px;border-radius:50%;background:var(--dda-card);opacity:.11;transition:transform .25s ease,opacity .25s ease}
	.dda-module:hover .dda-module-glow{opacity:.2;transform:scale(1.25)}
	.dda-module-icon{display:grid;place-items:center;flex:0 0 52px;width:52px;height:52px;border-radius:15px;background:var(--dda-card);color:#fff;font-size:27px;line-height:52px;box-shadow:0 8px 18px color-mix(in srgb,var(--dda-card) 28%,transparent)}
	.dda-module-copy{display:flex;flex:1;min-width:0;flex-direction:column;gap:5px}
	.dda-module-copy small{text-transform:uppercase;letter-spacing:.09em;color:var(--dda-card);font-size:10px;font-weight:700}
	.dda-module-copy strong{font-size:15px;line-height:1.3;overflow-wrap:anywhere}
	.dda-module--bobby{cursor:default}.dda-module--bobby:hover{transform:translateY(-4px)}
	.dda-module-actions{display:flex;flex-wrap:wrap;gap:7px;margin-top:5px}
	.dda-module-actions a{display:inline-flex;align-items:center;min-height:26px;padding:2px 9px;border:1px solid color-mix(in srgb,var(--dda-card) 40%,#d8dbe5);border-radius:999px;background:#fff;color:var(--dda-card);font-size:11px;font-weight:700;text-decoration:none;transition:background .18s ease,color .18s ease,transform .18s ease}
	.dda-module-actions a:hover,.dda-module-actions a:focus{background:var(--dda-card);color:#fff;transform:translateY(-1px)}
	.dda-module-actions a em{font-size:9px;font-style:normal;font-weight:600;opacity:.7}
	.dda-module .dda-versie{position:absolute;right:15px;bottom:11px;color:#727687;font-size:11px}
	.dda-module-arrow{flex:0 0 20px;color:var(--dda-card);opacity:.55;transition:transform .2s ease,opacity .2s ease}
	.dda-module:hover .dda-module-arrow{opacity:1;transform:translateX(4px)}
	.dda-module--whiteboard:hover .dda-module-arrow{transform:translateY(4px)}
	.dda-whiteboard{scroll-margin-top:48px;margin:28px 0 42px;padding:20px;border:1px solid #d9d5c8;border-radius:18px;background:#fff;box-shadow:0 12px 34px rgba(37,31,84,.08)}
	.dda-whiteboard-kop{display:flex;align-items:center;justify-content:space-between;gap:20px;margin:0 0 16px}
	.dda-whiteboard-kop small{text-transform:uppercase;letter-spacing:.09em;color:#bd8717;font-size:10px;font-weight:700}
	.dda-whiteboard-kop h2{margin:3px 0 5px;font-size:22px}.dda-whiteboard-kop p{margin:0;color:#646970}
	.dda-whiteboard .dhk-board{border:1px solid #d8d2c4;border-radius:12px;min-height:50vh;overflow:hidden}
	.dda-groepen{display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:16px;margin-top:16px}.dda-kader{border:2px solid #2271b1;border-radius:6px;padding:12px 16px;background:#fff}.dda-kader h2{margin:0 0 8px;font-size:16px}.dda-kader ul{margin:0;padding-left:18px;list-style:disc}.dda-kader li{margin:4px 0}.dda-versie{color:#646970;font-size:12px}
	@media(max-width:1200px){.dda-module,.dda-module:nth-child(n){grid-column:span 4}}
	@media(max-width:960px){.dda-module,.dda-module:nth-child(n){grid-column:span 6}}
	@media(max-width:782px){.dda-kop{align-items:flex-start;flex-direction:column;gap:14px;padding:18px}.dda-logo{width:280px;max-width:100%}.dda-collage{grid-template-columns:1fr}.dda-module,.dda-module:nth-child(n){grid-column:1;min-height:100px}.dda-whiteboard{padding:12px}.dda-whiteboard-kop{align-items:flex-start;flex-direction:column}.dda-whiteboard-kop .button{width:100%;text-align:center}}
	.dda-groep-blok{margin:18px 0;padding:18px 20px;border:1px solid #d9dce8;border-radius:18px;background:#fff;box-shadow:0 8px 22px rgba(31,35,60,.06)}
.dda-groep-kop{margin:0 0 12px;padding-bottom:10px;border-bottom:1px solid #eceef3}
.dda-groep-kop h2{margin:0;font-size:18px;color:var(--dda-card)}
.dda-groep-items{display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:10px}
.dda-groep-item{display:flex;align-items:center;gap:10px;padding:10px 12px;border:1px solid #e2e4e7;border-radius:10px;background:#f9fafb;color:#1d2327;text-decoration:none;transition:background .15s,border-color .15s,transform .15s}
.dda-groep-item:hover{background:#fff;border-color:#2271b1;transform:translateY(-2px);box-shadow:0 4px 12px rgba(34,113,177,.12)}
.dda-groep-item .dashicons{flex:0 0 auto;color:#2271b1;font-size:20px;width:20px;height:20px}
.dda-groep-item-tekst{flex:1 1 auto;min-width:0;display:flex;flex-direction:column;gap:2px}
.dda-groep-item-tekst strong{font-size:13px;line-height:1.3;overflow-wrap:anywhere}
.dda-groep-pijl{flex:0 0 auto;color:#8c8f94;transition:transform .15s,color .15s}
.dda-groep-item:hover .dda-groep-pijl{color:#2271b1;transform:translateX(3px)}
.dda-groep-item .dda-versie{color:#646970;font-size:11px}
@media(max-width:782px){.dda-groep-items{grid-template-columns:1fr}.dda-groep-blok{padding:14px}}
.dda-plugins-details,.dda-whiteboard-details{margin:18px 0;border:1px solid #d9dce8;border-radius:18px;background:#fff;box-shadow:0 8px 22px rgba(31,35,60,.06);overflow:hidden}
.dda-plugins-summary,.dda-whiteboard-summary{cursor:pointer;padding:14px 20px;font-weight:600;font-size:15px;color:#2937a8;background:linear-gradient(135deg,#f4f0ff,#fff0f6);list-style:none;display:flex;align-items:center;gap:8px}
.dda-whiteboard-summary{flex-direction:column;align-items:flex-start;gap:2px}
.dda-whiteboard-summary small{text-transform:uppercase;letter-spacing:.09em;color:#bd8717;font-size:10px;font-weight:700}
.dda-whiteboard-summary h2{margin:0;font-size:20px;color:#2937a8}
.dda-plugins-summary::before,.dda-whiteboard-summary::before{content:"▸";display:inline-block;transition:transform .2s}
details[open] > .dda-plugins-summary::before,details[open] > .dda-whiteboard-summary::before{transform:rotate(90deg)}
.dda-whiteboard-body{padding:16px 20px}
@media(max-width:782px){.dda-plugins-summary,.dda-whiteboard-summary{padding:12px 14px}}
.dda-plugins-details{margin:18px 0;border:1px solid #d9dce8;border-radius:18px;background:#fff;box-shadow:0 8px 22px rgba(31,35,60,.06);overflow:hidden}
.dda-plugins-summary{cursor:pointer;padding:14px 20px;font-weight:600;font-size:15px;color:#2937a8;background:linear-gradient(135deg,#f4f0ff,#fff0f6);list-style:none;display:flex;align-items:center;gap:8px}
.dda-plugins-summary::before{content:"▸";display:inline-block;transition:transform .2s}
details[open] > .dda-plugins-summary::before{transform:rotate(90deg)}
.dda-plugins-body{padding:14px 20px}
.dda-plugins-intro{color:#646970;font-size:12px;margin:0 0 10px}
.dda-plugins-sub{font-weight:600;font-size:12px;margin:8px 0 6px;color:#1d2327}
.dda-plugins-inactive-list{display:flex;flex-wrap:wrap;gap:6px;margin-bottom:10px}
.dda-plugins-inactive-item{display:inline-flex;align-items:center;gap:6px;padding:4px 10px;border:1px solid #f0b8b8;border-radius:999px;background:#fff5f5;font-size:11px;color:#b32d2e}
.dda-plugins-inactive-item small{color:#b32d2e;opacity:.7}
.dda-plugins-all{margin-top:10px;border:1px solid #eceef3;border-radius:8px;padding:8px 12px}
.dda-plugins-all summary{cursor:pointer;font-weight:600;font-size:12px;color:#2937a8}
.dda-plugins-table{width:100%;border-collapse:collapse;font-size:12px;margin-top:8px}
.dda-plugins-table th,.dda-plugins-table td{padding:6px 8px;border-bottom:1px solid #f0f0f1;text-align:left}
.dda-plugins-table th{font-weight:600;color:#1d2327;background:#f6f7f7}
.dda-plugins-table tr.is-inactive td{color:#b32d2e}
</style>';
}
add_action( 'admin_head', 'dda_menu_verberg' );


/**
 * Toont de DDA-plugins op de plugins-pagina in een uitklapbare sectie onderaan.
 */
function dda_backend_plugins_page_script() {
	$screen = function_exists( 'get_current_screen' ) ? get_current_screen() : null;
	if ( ! $screen || 'plugins' !== $screen->id ) { return; }
	?>
	<script>
	(function () {
		var rows = Array.from(document.querySelectorAll('tr[data-slug]')).filter(function (tr) {
			var slug = tr.getAttribute('data-slug') || '';
			var nameEl = tr.querySelector('.plugin-title strong, .plugin-title');
			var name = nameEl ? nameEl.textContent.trim() : '';
			return /^dda[-_]/i.test(slug) || /^DDA\s*[-–]/i.test(name);
		});
		if (!rows.length) return;
		var table = rows[0].closest('table');
		if (!table) return;
		var tbody = table.querySelector('tbody') || table;
		// verwijder de DDA-rijen uit hun oorspronkelijke plek
		rows.forEach(function (r) { r.parentNode.removeChild(r); });
		// bouw uitklapbare sectie
		var details = document.createElement('details');
		details.className = 'dda-plugins-sectie';
		details.style.cssText = 'margin:16px 0;border:1px solid #d9dce8;border-radius:12px;background:#fff;overflow:hidden';
		var summary = document.createElement('summary');
		summary.style.cssText = 'cursor:pointer;padding:12px 16px;font-weight:600;font-size:14px;color:#2937a8;background:linear-gradient(135deg,#f4f0ff,#fff0f6);list-style:none';
		summary.textContent = 'Digital Dope Advisors plugins (' + rows.length + ') — klik om uit te klappen';
		details.appendChild(summary);
		var wrap = document.createElement('div');
		wrap.style.cssText = 'padding:8px 12px';
		var miniTable = document.createElement('table');
		miniTable.className = 'wp-list-table widefat plugins';
		miniTable.style.cssText = 'box-shadow:none;border:0';
		var mb = document.createElement('tbody');
		rows.forEach(function (r) { mb.appendChild(r); });
		miniTable.appendChild(mb);
		wrap.appendChild(miniTable);
		details.appendChild(wrap);
		// plaats onder de hoofdtabel
		table.parentNode.insertBefore(details, table.nextSibling);
	})();
	</script>
	<?php
}
add_action( 'admin_footer', 'dda_backend_plugins_page_script' );

/**
 * Markeer DDA-plugins in de hoofdlijst (optioneel, voor herkenning).
 */
function dda_backend_plugins_row_class( $plugin_file, $plugin_data, $status ) {
	// geen wijziging; hook behouden voor toekomstig gebruik
}
