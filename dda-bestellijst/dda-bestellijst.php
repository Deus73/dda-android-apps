<?php
/**
 * Plugin Name: DDA - Bestellijst
 * Description: Gedeelde dashboardbestellijst met weekbestellingen, lage voorraad en groothandels met kopieerbare inloggegevens, plus Bestelling voorbereiden met zoeken, filters, bestelbon per leverancier en CSV-export.
 * Version: 1.2.7
 * Author: Deus Dust, Digital Dope Advisors
 * Author URI: https://www.DigitalDopeAdvisors.com
 * Plugin URI: https://github.com/Deus73
 * Requires PHP: 7.4
 */
defined( 'ABSPATH' ) || exit;

define( 'DDA_BESTELLIJST_VERSION', '1.2.7' );

/**
 * Asset-URL met een versie die meebeweegt met de bestandswijziging.
 * Zonder dit houdt de browser oude JS een jaar in cache na een update.
 */
function dda_bestellijst_asset( $relative ) {
	$relative = ltrim( $relative, '/' );
	$path = __DIR__ . '/' . $relative;
	return array(
		plugins_url( $relative, __FILE__ ),
		file_exists( $path ) ? (string) filemtime( $path ) : DDA_BESTELLIJST_VERSION,
	);
}

require_once __DIR__ . '/includes/dda-wholesalers.php';
require_once __DIR__ . '/includes/dda-ordering.php';

/**
 * Gedeelde bestellijst op het WordPress-dashboard.
 * De inhoud wordt in opties opgeslagen zodat iedere backendgebruiker dezelfde
 * lijst ziet. WooCommerce levert de actuele lage-voorraadlijst.
 */
function dda_bestellijst_defaults() {
	return array(
		'weekly'     => "Controleer de vaste weekbestelling en vul hieronder aan.",
		'wholesalers' => array(),
	);
}

function dda_bestellijst_data() {
	$data = get_option( 'dda_bestellijst', array() );
	$data = wp_parse_args( is_array( $data ) ? $data : array(), dda_bestellijst_defaults() );
	$data['weekly'] = is_string( $data['weekly'] ) ? $data['weekly'] : '';
	$data['wholesalers'] = is_array( $data['wholesalers'] ) ? $data['wholesalers'] : array();
	return $data;
}

function dda_bestellijst_products() {
	if ( ! function_exists( 'wc_get_products' ) ) {
		return array();
	}

	$products = wc_get_products( array(
		'limit'        => -1,
		'status'       => 'publish',
		'manage_stock' => true,
		'return'       => 'objects',
	) );
	$low_stock = array();
	$threshold = max( 0, (int) get_option( 'dda_bestellijst_threshold', 2 ) );

	foreach ( $products as $product ) {
		$quantity = $product->get_stock_quantity();
		if ( null === $quantity || (float) $quantity > $threshold ) {
			continue;
		}
		$low_stock[] = array(
			'id' => $product->get_id(),
			'name' => $product->get_name(),
			'image' => wp_get_attachment_image_url( $product->get_image_id(), 'woocommerce_thumbnail' ),
			'stock' => wc_format_decimal( $quantity, 0 ),
			'edit' => admin_url( 'post.php?post=' . $product->get_id() . '&action=edit' ),
		);
	}
	return $low_stock;
}

function dda_bestellijst_dashboard_enabled() {
	return (bool) get_option( 'dda_bestellijst_dashboard_enabled', 1 );
}

function dda_bestellijst_dashboard_widget() {
	if ( ! dda_bestellijst_dashboard_enabled() ) {
		return;
	}
	if ( current_user_can( 'read' ) ) {
		wp_add_dashboard_widget( 'dda-bestellijst', 'Bestellijst', 'dda_bestellijst_render' );
	}
}
add_action( 'wp_dashboard_setup', 'dda_bestellijst_dashboard_widget', 1 );

function dda_bestellijst_render() {
	$data = dda_bestellijst_data();
	$low_stock = dda_bestellijst_products();
	$nonce = wp_create_nonce( 'dda_bestellijst_save' );
	echo '<div class="dda-order-list" data-nonce="' . esc_attr( $nonce ) . '">';
	if ( current_user_can( 'manage_woocommerce' ) ) {
		$order_count = function_exists( 'dda_ordering_dashboard_count' ) ? dda_ordering_dashboard_count() : 0;
		$order_label = 'Bestelling voorbereiden';
		if ( $order_count > 0 ) {
			$order_label .= ' (' . $order_count . ')';
		}
		echo '<p class="dda-order-tools"><a class="button" href="' . esc_url( admin_url( 'admin.php?page=dda-bestellijst-order' ) ) . '">' . esc_html( $order_label ) . '</a></p>';
	}
	echo '<div class="dda-order-columns">';
	echo '<section class="dda-order-column"><h3>Iedere week bestellen</h3><p class="description">Zet elk product op een nieuwe regel voor een afbeeldingsvoorstel.</p><textarea class="dda-order-weekly" rows="9" placeholder="Zet hier de vaste weekbestelling...">' . esc_textarea( $data['weekly'] ) . '</textarea><span class="dda-order-status" aria-live="polite">Automatisch opgeslagen</span><div class="dda-weekly-matches" aria-live="polite"></div></section>';
	echo '<section class="dda-order-column"><h3>Bijna op</h3><p class="description">Gepubliceerd en beheerd op maximaal ' . esc_html( get_option( 'dda_bestellijst_threshold', 2 ) ) . ' stuks.</p>';
	if ( empty( $low_stock ) ) {
		echo '<p class="dda-order-empty">Geen actieve producten met lage voorraad.</p>';
	} else {
		// Bundel producten op nul per categorie; grotere groepen beginnen ingeklapt.
		$categories = array();
		$product_categories = array();
		foreach ( $low_stock as $product ) {
			$terms = wp_get_post_terms( $product['id'], 'product_cat' );
			$product_categories[ $product['id'] ] = is_wp_error( $terms ) ? array() : $terms;
			if ( (float) $product['stock'] !== 0.0 ) {
				continue;
			}
			foreach ( $product_categories[ $product['id'] ] as $term ) {
				if ( ! isset( $categories[ $term->term_id ] ) ) {
					$categories[ $term->term_id ] = array( 'name' => $term->name, 'count' => 0, 'items' => array() );
				}
				++$categories[ $term->term_id ]['count'];
			}
		}
		$remaining = array();
		foreach ( $low_stock as $product ) {
			$group = null;
			if ( (float) $product['stock'] === 0.0 ) {
				foreach ( $product_categories[ $product['id'] ] as $term ) {
					if ( isset( $categories[ $term->term_id ] ) && ( null === $group || $categories[ $term->term_id ]['count'] > $categories[ $group ]['count'] ) ) {
						$group = $term->term_id;
					}
				}
			}
			if ( null === $group ) {
				$remaining[] = $product;
			} else {
				$categories[ $group ]['items'][] = $product;
			}
		}
		echo '<ul class="dda-low-stock">';
		foreach ( $remaining as $product ) {
			dda_bestellijst_product_row( $product );
		}
		echo '</ul>';
		foreach ( $categories as $category ) {
			if ( empty( $category['items'] ) ) {
				continue;
			}
			echo '<details class="dda-stock-category"' . ( count( $category['items'] ) < 4 ? ' open' : '' ) . '><summary>' . esc_html( $category['name'] ) . ' <span>(' . esc_html( count( $category['items'] ) ) . ' op 0)</span></summary><ul class="dda-low-stock">';
			foreach ( $category['items'] as $product ) {
				dda_bestellijst_product_row( $product );
			}
			echo '</ul></details>';
		}
	}
	echo '</section>';
	dda_wholesalers_render();
	echo '</div></div>';
}

function dda_bestellijst_product_row( $product ) {
	echo '<li><a class="dda-stock-product" href="' . esc_url( $product['edit'] ) . '">' . esc_html( $product['name'] );
	if ( ! empty( $product['image'] ) ) {
		echo '<span class="dda-stock-preview"><img src="' . esc_url( $product['image'] ) . '" alt="" loading="lazy"></span>';
	}
	echo '</a><strong>' . esc_html( $product['stock'] ) . '</strong></li>';
}

function dda_bestellijst_wholesaler_row( $index, $wholesaler ) {
	$name = isset( $wholesaler['name'] ) ? $wholesaler['name'] : '';
	$site = isset( $wholesaler['site'] ) ? $wholesaler['site'] : '';
	$login = isset( $wholesaler['login'] ) ? $wholesaler['login'] : '';
	echo '<div class="dda-wholesaler" data-index="' . esc_attr( $index ) . '"><input class="dda-wholesaler-name" type="text" value="' . esc_attr( $name ) . '" placeholder="Naam groothandel" aria-label="Naam groothandel"><input class="dda-wholesaler-site" type="url" value="' . esc_attr( $site ) . '" placeholder="Website URL" aria-label="Website URL"><input class="dda-wholesaler-login" type="url" value="' . esc_attr( $login ) . '" placeholder="Inlogpagina URL" aria-label="Inlogpagina URL"><span><a class="button button-small dda-wholesaler-site-link" href="' . esc_url( $site ) . '" target="_blank" rel="noopener">Website</a><a class="button button-small dda-wholesaler-login-link" href="' . esc_url( $login ) . '" target="_blank" rel="noopener">Inloggen</a><button type="button" class="button-link-delete dda-remove-wholesaler" aria-label="Groothandel verwijderen">Verwijder</button></span></div>';
}

function dda_bestellijst_save() {
	check_ajax_referer( 'dda_bestellijst_save', 'nonce' );
	if ( ! current_user_can( 'read' ) ) {
		wp_send_json_error( array( 'message' => 'Geen toestemming.' ), 403 );
	}
	$weekly = isset( $_POST['weekly'] ) ? sanitize_textarea_field( wp_unslash( $_POST['weekly'] ) ) : '';
	$raw = isset( $_POST['wholesalers'] ) ? json_decode( wp_unslash( $_POST['wholesalers'] ), true ) : array();
	$wholesalers = array();
	if ( is_array( $raw ) ) {
		foreach ( $raw as $item ) {
			if ( ! is_array( $item ) ) {
				continue;
			}
			$name = isset( $item['name'] ) ? sanitize_text_field( $item['name'] ) : '';
			$site = isset( $item['site'] ) ? esc_url_raw( $item['site'] ) : '';
			$login = isset( $item['login'] ) ? esc_url_raw( $item['login'] ) : '';
			if ( $name || $site || $login ) {
				$wholesalers[] = compact( 'name', 'site', 'login' );
			}
		}
	}
	$data = dda_bestellijst_data();
	$data['weekly'] = $weekly;
	update_option( 'dda_bestellijst', $data, false );
	wp_send_json_success();
}
add_action( 'wp_ajax_dda_bestellijst_save', 'dda_bestellijst_save' );

function dda_bestellijst_find_image() {
	check_ajax_referer( 'dda_bestellijst_save', 'nonce' );
	if ( ! current_user_can( 'read' ) ) {
		wp_send_json_error( array(), 403 );
	}
	$query = isset( $_POST['query'] ) ? sanitize_text_field( wp_unslash( $_POST['query'] ) ) : '';
	$query = trim( preg_replace( '/^\s*(?:[-*•]|\d+\s*[x×])\s*/u', '', $query ) );
	if ( mb_strlen( $query ) < 3 || mb_strlen( $query ) > 120 ) {
		wp_send_json_success( null );
	}
	$cache_key = 'dda_img_' . md5( $query );
	$cached = get_transient( $cache_key );
	if ( false !== $cached ) {
		wp_send_json_success( $cached ? $cached : null );
	}
	$result = null;
	if ( function_exists( 'wc_get_products' ) ) {
		$products = wc_get_products( array( 'status' => 'publish', 'limit' => 5, 's' => $query ) );
		foreach ( $products as $product ) {
			$image = wp_get_attachment_image_url( $product->get_image_id(), 'woocommerce_thumbnail' );
			if ( $image ) {
				$result = array( 'name' => $product->get_name(), 'image' => $image, 'url' => get_permalink( $product->get_id() ), 'source' => 'DDA' );
				break;
			}
		}
	}
	if ( ! $result ) {
		$url = add_query_arg( array( 'search' => $query, 'per_page' => 5, '_fields' => 'name,permalink,images' ), 'https://www.deheksenketel.com/wp-json/wc/store/v1/products' );
		$response = wp_remote_get( $url, array( 'timeout' => 5, 'redirection' => 2 ) );
		if ( ! is_wp_error( $response ) && 200 === wp_remote_retrieve_response_code( $response ) ) {
			$products = json_decode( wp_remote_retrieve_body( $response ), true );
			if ( is_array( $products ) ) {
				foreach ( $products as $product ) {
					if ( ! empty( $product['images'][0]['thumbnail'] ) && ! empty( $product['name'] ) && ! empty( $product['permalink'] ) ) {
						$result = array( 'name' => wp_strip_all_tags( $product['name'] ), 'image' => esc_url_raw( $product['images'][0]['thumbnail'] ), 'url' => esc_url_raw( $product['permalink'] ), 'source' => 'DDA' );
						break;
					}
				}
			}
		}
	}
	set_transient( $cache_key, $result ? $result : array(), $result ? 12 * HOUR_IN_SECONDS : 5 * MINUTE_IN_SECONDS );
	wp_send_json_success( $result );
}
add_action( 'wp_ajax_dda_bestellijst_find_image', 'dda_bestellijst_find_image' );

function dda_bestellijst_assets() {
	if ( 'index.php' !== $GLOBALS['pagenow'] ) {
		return;
	}
	?>
	<style>
		.dda-weekly-matches{display:grid;gap:6px;margin-top:10px}.dda-weekly-match{display:flex;align-items:center;gap:8px;padding:6px;border:1px solid #eee;border-radius:5px;text-decoration:none}.dda-weekly-match img{width:44px;height:44px;object-fit:contain}.dda-weekly-match span{min-width:0;overflow-wrap:anywhere}.dda-weekly-match small{display:block;color:#646970}.dda-weekly-unmatched{color:#646970;font-size:12px}
		.dda-stock-product{position:relative}.dda-stock-preview{display:none;position:absolute;z-index:100;left:0;bottom:100%;margin-bottom:6px;padding:5px;border:1px solid #c3c4c7;border-radius:5px;background:#fff;box-shadow:0 4px 16px rgba(0,0,0,.2);pointer-events:none}.dda-stock-preview img{display:block;width:160px;height:160px;object-fit:contain}.dda-stock-product:hover .dda-stock-preview,.dda-stock-product:focus .dda-stock-preview{display:block}
		.dda-stock-category{margin-top:8px;border:1px solid #dcdcde;border-radius:5px;padding:8px}.dda-stock-category summary{cursor:pointer;font-weight:600}.dda-stock-category summary span{color:#646970;font-weight:400;font-size:12px}
		.dda-order-tools{margin:0;padding:16px 16px 0}
		#dda-bestellijst{width:100%;clear:both}#dda-bestellijst .inside{padding:0}.dda-order-columns{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:16px;padding:16px;background:#f6f7f7}.dda-order-column{min-width:0;padding:14px;border:1px solid #dcdcde;border-radius:8px;background:#fff}.dda-order-column h3{margin:0 0 10px;color:#1d2327}.dda-order-column textarea{width:100%;min-height:150px;resize:vertical}.dda-order-status{display:block;margin-top:6px;color:#646970;font-size:11px}.dda-order-status.is-saving{color:#b26200}.dda-order-status.is-saved{color:#16803c}.dda-low-stock{margin:8px 0 0;padding:0;list-style:none}.dda-low-stock li{display:flex;justify-content:space-between;gap:8px;padding:7px 0;border-bottom:1px solid #f0f0f1}.dda-low-stock li a{overflow-wrap:anywhere}.dda-low-stock strong{white-space:nowrap;color:#b32d2e}.dda-order-empty{color:#646970}.dda-wholesaler{display:grid;grid-template-columns:1fr;gap:5px;margin-bottom:12px;padding-bottom:12px;border-bottom:1px solid #f0f0f1}.dda-wholesaler input{width:100%}.dda-wholesaler>span{display:flex;flex-wrap:wrap;align-items:center;gap:5px}.dda-remove-wholesaler{margin-left:auto}.dda-add-wholesaler{margin-top:2px}.dda-order-column .description{font-size:11px}
		@media(max-width:1100px){.dda-order-columns{grid-template-columns:1fr 1fr}.dda-order-column:first-child{grid-column:span 2}}@media(max-width:700px){.dda-order-columns{grid-template-columns:1fr}.dda-order-column:first-child{grid-column:auto}}
	</style>
	<script>
	(function(){
		var root=document.querySelector('.dda-order-list'); if(!root){return;}
		// De drie bestellijstkolommen gebruiken de volle breedte boven het dashboardraster.
		var widget=document.getElementById('dda-bestellijst'), grid=document.getElementById('dashboard-widgets');
		if(widget && grid && grid.parentNode){grid.parentNode.insertBefore(widget,grid);}
		var matchTimer, matchVersion=0, matchCache=Object.create(null), matches=root.querySelector('.dda-weekly-matches'), weekly=root.querySelector('.dda-order-weekly');
		function refreshMatches(){
			var version=++matchVersion;clearTimeout(matchTimer);
			matchTimer=setTimeout(function(){
				var lines=weekly.value.split(/\r?\n/).map(function(s){return s.trim();}).filter(function(s){return s.length>=3;}).slice(0,30);
				matches.replaceChildren();
				lines.forEach(function(line){
					var item=document.createElement('div');item.className='dda-weekly-unmatched';item.textContent='Zoeken: '+line;matches.appendChild(item);
					function show(result){if(version!==matchVersion){return;}if(!result){item.textContent='Geen afbeelding gevonden: '+line;return;}var a=document.createElement('a');a.className='dda-weekly-match';a.href=result.url;a.target='_blank';a.rel='noopener noreferrer';var img=document.createElement('img');img.src=result.image;img.alt='';img.loading='lazy';var text=document.createElement('span'), small=document.createElement('small');text.textContent=result.name;small.textContent='Voorstel voor: '+line+' · '+result.source;text.appendChild(small);a.appendChild(img);a.appendChild(text);item.replaceWith(a);}
					if(Object.prototype.hasOwnProperty.call(matchCache,line)){show(matchCache[line]);return;}
					var body=new FormData();body.append('action','dda_bestellijst_find_image');body.append('nonce',root.dataset.nonce);body.append('query',line);
					fetch(ajaxurl,{method:'POST',body:body,credentials:'same-origin'}).then(function(r){if(!r.ok){throw new Error('zoekfout');}return r.json();}).then(function(data){if(!data.success){throw new Error('zoekfout');}matchCache[line]=data.data;show(data.data);}).catch(function(){if(version===matchVersion){item.textContent='Zoeken mislukt: '+line;}});
				});
			},800);
		}
		weekly.addEventListener('input',refreshMatches);refreshMatches();
		var timer, status=root.querySelector('.dda-order-status');
		function rows(){return Array.prototype.map.call(root.querySelectorAll('.dda-wholesaler'),function(row){return {name:row.querySelector('.dda-wholesaler-name').value,site:row.querySelector('.dda-wholesaler-site').value,login:row.querySelector('.dda-wholesaler-login').value};});}
		function save(){clearTimeout(timer);status.textContent='Opslaan...';status.className='dda-order-status is-saving';timer=setTimeout(function(){var body=new FormData();body.append('action','dda_bestellijst_save');body.append('nonce',root.dataset.nonce);body.append('weekly',root.querySelector('.dda-order-weekly').value);body.append('wholesalers',JSON.stringify(rows()));fetch(ajaxurl,{method:'POST',body:body,credentials:'same-origin'}).then(function(r){return r.json();}).then(function(result){status.textContent=result.success?'Automatisch opgeslagen':'Opslaan mislukt';status.className='dda-order-status '+(result.success?'is-saved':'is-saving');}).catch(function(){status.textContent='Opslaan mislukt';status.className='dda-order-status is-saving';});},500);}
		function updateLinks(row){row.querySelector('.dda-wholesaler-site-link').href=row.querySelector('.dda-wholesaler-site').value;row.querySelector('.dda-wholesaler-login-link').href=row.querySelector('.dda-wholesaler-login').value;}
		weekly.addEventListener('input',save);
		root.addEventListener('click',function(event){if(event.target.classList.contains('dda-remove-wholesaler')){event.target.closest('.dda-wholesaler').remove();save();}if(event.target.classList.contains('dda-add-wholesaler')){var row=document.createElement('div');row.className='dda-wholesaler';row.innerHTML='<input class="dda-wholesaler-name" type="text" placeholder="Naam groothandel" aria-label="Naam groothandel"><input class="dda-wholesaler-site" type="url" placeholder="Website URL" aria-label="Website URL"><input class="dda-wholesaler-login" type="url" placeholder="Inlogpagina URL" aria-label="Inlogpagina URL"><span><a class="button button-small dda-wholesaler-site-link" href="#" target="_blank" rel="noopener">Website</a><a class="button button-small dda-wholesaler-login-link" href="#" target="_blank" rel="noopener">Inloggen</a><button type="button" class="button-link-delete dda-remove-wholesaler">Verwijder</button></span>';root.querySelector('.dda-wholesalers').appendChild(row);row.querySelector('.dda-wholesaler-name').focus();save();}});
	}());
	</script>
	<?php
}
add_action( 'admin_footer', 'dda_bestellijst_assets' );


/**
 * Dashboard-widget aan/uit zetten vanuit het DDA-backendmenu.
 */
function dda_bestellijst_toggle_dashboard_handler() {
	if ( ! current_user_can( 'manage_woocommerce' ) && ! current_user_can( 'manage_options' ) ) {
		wp_die( 'Geen toegang.' );
	}
	check_admin_referer( 'dda_bestellijst_toggle_dashboard' );
	$enabled = isset( $_POST['enabled'] ) ? 1 : 0;
	update_option( 'dda_bestellijst_dashboard_enabled', $enabled );
	$redirect = wp_get_referer();
	if ( ! $redirect ) {
		$redirect = admin_url( 'admin.php?page=dda-bestellijst' );
	}
	wp_safe_redirect( $redirect );
	exit;
}
add_action( 'admin_post_dda_bestellijst_toggle_dashboard', 'dda_bestellijst_toggle_dashboard_handler' );
