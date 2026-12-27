<?php
defined( 'ABSPATH' ) || exit;

function dda_ordering_cap() {
	return current_user_can( 'manage_options' ) || current_user_can( 'manage_woocommerce' ) ? 'manage_woocommerce' : '';
}

function dda_ordering_status_labels() {
	return array(
		'open'      => 'Nog bestellen',
		'ordered'   => 'Besteld',
		'received'  => 'Binnen',
	);
}

function dda_ordering_threshold() {
	return max( 0, (float) get_option( 'dda_bestellijst_threshold', 2 ) );
}

function dda_ordering_order() {
	$order = get_option( 'dda_bestellijst_order' );
	if ( ! is_array( $order ) ) {
		$order = array();
	}
	$order = wp_parse_args( $order, array( 'items' => array(), 'updated' => 0 ) );
	$order['items'] = is_array( $order['items'] ) ? $order['items'] : array();
	foreach ( $order['items'] as $index => $item ) {
		$item = wp_parse_args( is_array( $item ) ? $item : array(), array( 'product_id' => 0, 'quantity' => 1, 'supplier_id' => '', 'status' => 'open' ) );
		$item['product_id'] = absint( $item['product_id'] );
		$item['quantity'] = max( 0, (float) $item['quantity'] );
		$item['supplier_id'] = sanitize_text_field( $item['supplier_id'] );
		if ( ! isset( dda_ordering_status_labels()[ $item['status'] ] ) ) {
			$item['status'] = 'open';
		}
		$order['items'][ $index ] = $item;
	}
	return $order;
}

function dda_ordering_supplier_options() {
	$rows = array();
	if ( function_exists( 'dda_wholesalers_rows' ) ) {
		$rows = dda_wholesalers_rows();
	}
	return array_map( static function ( $row, $index ) {
		return array(
			'id' => isset( $row['id'] ) ? $row['id'] : 'legacy-' . $index,
			'name' => isset( $row['name'] ) ? $row['name'] : ( 'Groothandel ' . ( $index + 1 ) ),
		);
	}, $rows, array_keys( $rows ) );
}

function dda_ordering_supplier_name( $id ) {
	foreach ( dda_ordering_supplier_options() as $supplier ) {
		if ( $supplier['id'] === $id ) {
			return $supplier['name'];
		}
	}
	return '';
}

/**
 * Product-ID's waarvan de naam of SKU de zoekterm bevat.
 * WooCommerce' eigen zoekveld doorzoekt ook omschrijvingen, wat hier ruis geeft.
 */
function dda_ordering_search_ids( $search ) {
	global $wpdb;
	$like = '%' . $wpdb->esc_like( $search ) . '%';
	$sql = $wpdb->prepare(
		"SELECT DISTINCT p.ID FROM {$wpdb->posts} p
		 LEFT JOIN {$wpdb->postmeta} pm ON pm.post_id = p.ID AND pm.meta_key = '_sku'
		 WHERE p.post_type = 'product' AND p.post_status = 'publish'
		   AND ( p.post_title LIKE %s OR pm.meta_value LIKE %s )
		 ORDER BY p.post_title ASC
		 LIMIT 500",
		$like,
		$like
	);
	return array_map( 'absint', (array) $wpdb->get_col( $sql ) );
}

function dda_ordering_products( $args = array() ) {
	if ( ! function_exists( 'wc_get_products' ) ) {
		return array();
	}
	$args = wp_parse_args( $args, array( 'search' => '', 'supplier' => '', 'stock' => '', 'page' => 1, 'per_page' => 20 ) );
	$per_page = max( 1, min( 100, (int) $args['per_page'] ) );
	$page = max( 1, (int) $args['page'] );
	$search = trim( (string) $args['search'] );
	$filtered = '' !== $search || '' !== $args['stock'] || '' !== $args['supplier'];
	$query = array(
		'status'  => 'publish',
		'orderby' => 'title',
		'order'   => 'ASC',
		'return'  => 'objects',
	);
	if ( $filtered ) {
		$query['limit'] = -1;
		if ( '' !== $search ) {
			$ids = dda_ordering_search_ids( $search );
			if ( ! $ids ) {
				return array();
			}
			$query['include'] = $ids;
		}
	} else {
		$query['limit'] = $per_page;
		$query['offset'] = ( $page - 1 ) * $per_page;
	}
	$products = wc_get_products( $query );
	$stock_filter = '' !== $args['stock'];
	$low_only = 'low' === $args['stock'];
	$out_only = 'out' === $args['stock'];
	$threshold = dda_ordering_threshold();
	$supplier_wanted = '' !== $args['supplier'];
	$results = array();
	foreach ( $products as $product ) {
		$quantity = $product->get_stock_quantity();
		if ( $stock_filter ) {
			if ( null === $quantity ) {
				continue;
			}
			if ( $low_only && (float) $quantity > $threshold ) {
				continue;
			}
			if ( $out_only && (float) $quantity > 0 ) {
				continue;
			}
		}
		$supplier_id = get_post_meta( $product->get_id(), '_dda_supplier', true );
		if ( $supplier_wanted && (string) $supplier_id !== (string) $args['supplier'] ) {
			continue;
		}
		$results[] = array(
			'id' => $product->get_id(),
			'name' => $product->get_name(),
			'sku' => $product->get_sku(),
			'image' => wp_get_attachment_image_url( $product->get_image_id(), 'woocommerce_thumbnail' ),
			'stock' => null === $quantity ? '' : wc_format_decimal( $quantity, 0 ),
			'supplier_id' => (string) $supplier_id,
			'edit' => get_edit_post_link( $product->get_id(), 'raw' ),
		);
	}
	if ( $filtered ) {
		$results = array_slice( $results, ( $page - 1 ) * $per_page, $per_page );
	}
	return $results;
}

/**
 * Bestellijstregels met productgegevens, gesorteerd op leverancier en naam.
 * Regels waarvan het product niet meer bestaat worden overgeslagen.
 */
function dda_ordering_items_full() {
	$items = dda_ordering_order()['items'];
	if ( ! $items || ! function_exists( 'wc_get_products' ) ) {
		return array();
	}
	$ids = array();
	foreach ( $items as $item ) {
		$ids[ $item['product_id'] ] = true;
	}
	$products = array();
	foreach ( wc_get_products( array( 'include' => array_keys( $ids ), 'limit' => -1, 'return' => 'objects' ) ) as $product ) {
		$products[ $product->get_id() ] = $product;
	}
	$labels = dda_ordering_status_labels();
	$out = array();
	foreach ( $items as $item ) {
		$product = $products[ $item['product_id'] ] ?? null;
		if ( ! $product ) {
			continue;
		}
		$quantity = $product->get_stock_quantity();
		$out[] = array(
			'product_id' => $item['product_id'],
			'quantity' => $item['quantity'],
			'supplier_id' => $item['supplier_id'],
			'supplier' => dda_ordering_supplier_name( $item['supplier_id'] ),
			'status' => $item['status'],
			'status_label' => $labels[ $item['status'] ],
			'name' => $product->get_name(),
			'sku' => $product->get_sku(),
			'stock' => null === $quantity ? '' : wc_format_decimal( $quantity, 0 ),
			'edit' => get_edit_post_link( $product->get_id(), 'raw' ),
		);
	}
	usort( $out, static function ( $a, $b ) {
		$a_key = ( '' === $a['supplier'] ? '~' : $a['supplier'] ) . '|' . $a['name'];
		$b_key = ( '' === $b['supplier'] ? '~' : $b['supplier'] ) . '|' . $b['name'];
		return strcasecmp( $a_key, $b_key );
	} );
	return $out;
}

function dda_ordering_group_items( $items ) {
	$groups = array();
	foreach ( $items as $item ) {
		$key = $item['supplier_id'];
		if ( ! isset( $groups[ $key ] ) ) {
			$groups[ $key ] = array(
				'id' => $key,
				'name' => $item['supplier'],
				'items' => array(),
			);
		}
		$groups[ $key ]['items'][] = $item;
	}
	return array_values( $groups );
}

/**
 * Producten op of onder de voorraaddrempel, met een besteladvies.
 * Het advies vult de drempel aan plus een buffer van één.
 */
function dda_ordering_low_products() {
	if ( ! function_exists( 'wc_get_products' ) ) {
		return array();
	}
	$threshold = dda_ordering_threshold();
	$out = array();
	foreach ( wc_get_products( array( 'status' => 'publish', 'limit' => -1, 'orderby' => 'title', 'order' => 'ASC', 'return' => 'objects' ) ) as $product ) {
		$quantity = $product->get_stock_quantity();
		if ( null === $quantity || (float) $quantity > $threshold ) {
			continue;
		}
		$out[] = array(
			'product_id' => $product->get_id(),
			'name' => $product->get_name(),
			'quantity' => max( 1, (int) ceil( ( $threshold + 1 ) - (float) $quantity ) ),
			'supplier_id' => (string) get_post_meta( $product->get_id(), '_dda_supplier', true ),
		);
	}
	return $out;
}

function dda_ordering_low_new_count() {
	$on_list = array();
	foreach ( dda_ordering_order()['items'] as $item ) {
		$on_list[ $item['product_id'] ] = true;
	}
	$count = 0;
	foreach ( dda_ordering_low_products() as $product ) {
		if ( empty( $on_list[ $product['product_id'] ] ) ) {
			$count++;
		}
	}
	return $count;
}

function dda_ordering_dashboard_count() {
	return count( dda_ordering_order()['items'] );
}

function dda_ordering_screen() {
	if ( ! current_user_can( 'manage_woocommerce' ) ) {
		wp_die( 'Geen toegang tot Bestelling voorbereiden.' );
	}
	if ( isset( $_GET['view'] ) && 'bon' === sanitize_key( wp_unslash( $_GET['view'] ) ) ) {
		dda_ordering_print_view();
		return;
	}
	$tab = isset( $_GET['tab'] ) ? sanitize_key( wp_unslash( $_GET['tab'] ) ) : 'products';
	if ( ! in_array( $tab, array( 'products', 'order' ), true ) ) {
		$tab = 'products';
	}
	$products_url = admin_url( 'admin.php?page=dda-bestellijst-order' );
	?>
	<div class="wrap dda-ordering">
		<h1>Bestelling voorbereiden</h1>
		<p class="description">Zoek producten, zet ze op de bestellijst met een aantal en leverancier, en exporteer of print de bon per leverancier.</p>
		<h2 class="nav-tab-wrapper">
			<a class="nav-tab<?php echo 'products' === $tab ? ' nav-tab-active' : ''; ?>" href="<?php echo esc_url( add_query_arg( 'tab', 'products', $products_url ) ); ?>">Producten zoeken</a>
			<a class="nav-tab<?php echo 'order' === $tab ? ' nav-tab-active' : ''; ?>" href="<?php echo esc_url( add_query_arg( 'tab', 'order', $products_url ) ); ?>">Bestellijst</a>
		</h2>
		<div id="dda-ordering-app" data-nonce="<?php echo esc_attr( wp_create_nonce( 'dda_ordering' ) ); ?>" data-tab="<?php echo esc_attr( $tab ); ?>" data-bon="<?php echo esc_url( $products_url ); ?>"></div>
	</div>
	<?php
	list( $script_url, $script_ver ) = dda_bestellijst_asset( 'assets/dda-ordering.js' );
	list( $style_url, $style_ver ) = dda_bestellijst_asset( 'assets/dda-ordering.css' );
	wp_enqueue_script( 'dda-ordering', $script_url, array(), $script_ver, true );
	wp_enqueue_style( 'dda-ordering', $style_url, array(), $style_ver );
}

/**
 * Printbare bestelbon, gegroepeerd per leverancier.
 * Zonder supplier-parameter staan alle leveranciers op de bon.
 */
function dda_ordering_print_view() {
	$supplier = isset( $_GET['supplier'] ) ? sanitize_text_field( wp_unslash( $_GET['supplier'] ) ) : '';
	$items = dda_ordering_items_full();
	if ( '' !== $supplier ) {
		$items = array_values( array_filter( $items, static function ( $item ) use ( $supplier ) {
			return $item['supplier_id'] === $supplier;
		} ) );
	}
	$groups = dda_ordering_group_items( $items );
	$total_quantity = 0;
	foreach ( $items as $item ) {
		$total_quantity += (float) $item['quantity'];
	}
	$item_count = count( $items );
	$item_label = 1 === $item_count ? 'regel' : 'regels';
	$quantity_label = 1.0 === (float) $total_quantity ? 'stuk' : 'stuks';
	$back = admin_url( 'admin.php?page=dda-bestellijst-order&tab=order' );
	?>
	<div class="wrap dda-bon">
		<div class="dda-bon-tools">
			<button type="button" class="button button-primary" id="dda-bon-print">Afdrukken</button>
			<a class="button" href="<?php echo esc_url( $back ); ?>">Terug naar bestellijst</a>
		</div>
		<header class="dda-bon-head">
			<h1>Bestelbon</h1>
			<p><?php echo esc_html( get_bloginfo( 'name' ) ); ?> · <?php echo esc_html( wp_date( 'j F Y' ) ); ?> · <?php echo (int) $item_count; ?> <?php echo esc_html( $item_label ); ?> · <?php echo esc_html( wc_format_decimal( $total_quantity, 0 ) ); ?> <?php echo esc_html( $quantity_label ); ?></p>
		</header>
		<?php if ( ! $groups ) : ?>
			<p>De bestellijst is leeg. Zet eerst producten op de lijst.</p>
		<?php endif; ?>
		<?php foreach ( $groups as $group ) : ?>
			<?php
			$group_quantity = 0;
			foreach ( $group['items'] as $group_item ) {
				$group_quantity += (float) $group_item['quantity'];
			}
			$group_count = count( $group['items'] );
			?>
			<section class="dda-bon-group">
				<h2>
					<?php echo esc_html( '' === $group['name'] ? 'Geen leverancier' : $group['name'] ); ?>
					<span><?php echo (int) $group_count; ?> <?php echo esc_html( $group_count === 1 ? 'regel' : 'regels' ); ?> · <?php echo esc_html( wc_format_decimal( $group_quantity, 0 ) ); ?> <?php echo esc_html( 1.0 === (float) $group_quantity ? 'stuk' : 'stuks' ); ?></span>
				</h2>
				<table class="widefat">
					<thead>
						<tr>
							<th scope="col" class="dda-bon-qty">Aantal</th>
							<th scope="col">Product</th>
							<th scope="col">SKU</th>
							<th scope="col">Voorraad</th>
							<th scope="col">Status</th>
						</tr>
					</thead>
					<tbody>
						<?php foreach ( $group['items'] as $item ) : ?>
							<tr>
								<td class="dda-bon-qty"><?php echo esc_html( wc_format_decimal( $item['quantity'], 0 ) ); ?></td>
								<td><?php echo esc_html( $item['name'] ); ?></td>
								<td><?php echo esc_html( '' === $item['sku'] ? '-' : $item['sku'] ); ?></td>
								<td><?php echo esc_html( '' === $item['stock'] ? '-' : $item['stock'] ); ?></td>
								<td><?php echo esc_html( $item['status_label'] ); ?></td>
							</tr>
						<?php endforeach; ?>
					</tbody>
				</table>
			</section>
		<?php endforeach; ?>
	</div>
	<style>
		.dda-bon{max-width:900px}
		.dda-bon-tools{display:flex;gap:8px;margin:16px 0}
		.dda-bon-tools .button{min-height:44px;display:inline-flex;align-items:center;justify-content:center;padding:0 16px}
		.dda-bon-head h1{margin-bottom:4px}
		.dda-bon-head p{margin-top:0;color:#50575e}
		.dda-bon-group{margin-top:28px;break-inside:avoid}
		.dda-bon-group h2{display:flex;flex-wrap:wrap;align-items:baseline;gap:12px;margin-bottom:8px;font-size:16px}
		.dda-bon-group h2 span{font-size:13px;font-weight:400;color:#50575e}
		.dda-bon-qty{white-space:nowrap;font-weight:600}
		@media print{
			#adminmenumain,#wpadminbar,#wpfooter,#screen-meta,#screen-meta-links,.dda-bon-tools,.notice,.update-nag{display:none!important}
			#wpcontent,#wpbody-content{padding-left:0!important;margin:0!important}
			html.wp-toolbar{padding-top:0!important}
			body{background:#fff}
			.dda-bon{max-width:none}
			.dda-bon-group{page-break-inside:avoid}
			.dda-bon-group table{box-shadow:none;border:1px solid #000}
			.dda-bon-group th,.dda-bon-group td{border-bottom:1px solid #999}
		}
	</style>
	<script>
		document.getElementById('dda-bon-print').addEventListener('click', function () {
			window.print();
		});
	</script>
	<?php
}

function dda_ordering_menu() {
	$cap = dda_ordering_cap();
	if ( $cap ) {
		add_submenu_page( 'woocommerce', 'Bestelling voorbereiden', 'Bestelling voorbereiden', $cap, 'dda-bestellijst-order', 'dda_ordering_screen' );
	}
}
add_action( 'admin_menu', 'dda_ordering_menu' );

function dda_ordering_ajax() {
	check_ajax_referer( 'dda_ordering', 'nonce' );
	if ( ! current_user_can( 'manage_woocommerce' ) ) {
		wp_send_json_error( array( 'message' => 'Geen toegang.' ), 403 );
	}
	nocache_headers();
	$operation = sanitize_key( $_POST['operation'] ?? '' );

	if ( 'list' === $operation ) {
		wp_send_json_success( array(
			'items' => dda_ordering_items_full(),
			'suppliers' => dda_ordering_supplier_options(),
			'statuses' => dda_ordering_status_labels(),
			'low_count' => dda_ordering_low_new_count(),
			'threshold' => dda_ordering_threshold(),
		) );
	}

	if ( 'products' === $operation ) {
		wp_send_json_success( array(
			'products' => dda_ordering_products( array(
				'search' => isset( $_POST['search'] ) ? sanitize_text_field( wp_unslash( $_POST['search'] ) ) : '',
				'supplier' => isset( $_POST['supplier'] ) ? sanitize_text_field( wp_unslash( $_POST['supplier'] ) ) : '',
				'stock' => isset( $_POST['stock'] ) ? sanitize_key( wp_unslash( $_POST['stock'] ) ) : '',
				'page' => isset( $_POST['page'] ) ? absint( $_POST['page'] ) : 1,
			) ),
		) );
	}

	if ( 'save' === $operation ) {
		$raw = json_decode( wp_unslash( $_POST['items'] ?? '' ), true );
		if ( ! is_array( $raw ) || count( $raw ) > 500 ) {
			wp_send_json_error( array( 'message' => 'Ongeldige bestellijst.' ), 400 );
		}
		$known = array();
		foreach ( wc_get_products( array( 'status' => 'publish', 'limit' => -1, 'return' => 'objects' ) ) as $product ) {
			$known[ $product->get_id() ] = true;
		}
		$suppliers = array();
		foreach ( dda_ordering_supplier_options() as $supplier ) {
			$suppliers[ $supplier['id'] ] = true;
		}
		$items = array();
		$seen = array();
		foreach ( $raw as $item ) {
			if ( ! is_array( $item ) ) {
				continue;
			}
			$product_id = absint( $item['product_id'] ?? 0 );
			if ( ! $product_id || empty( $known[ $product_id ] ) ) {
				wp_send_json_error( array( 'message' => 'Product bestaat niet (meer).' ), 400 );
			}
			if ( isset( $seen[ $product_id ] ) ) {
				wp_send_json_error( array( 'message' => 'Product staat al op de bestellijst.' ), 400 );
			}
			$seen[ $product_id ] = true;
			$quantity = isset( $item['quantity'] ) ? (float) $item['quantity'] : 1;
			$status = sanitize_key( $item['status'] ?? 'open' );
			$supplier_id = sanitize_text_field( $item['supplier_id'] ?? '' );
			$items[] = array(
				'product_id' => $product_id,
				'quantity' => $quantity > 0 ? $quantity : 1,
				'status' => isset( dda_ordering_status_labels()[ $status ] ) ? $status : 'open',
				'supplier_id' => isset( $suppliers[ $supplier_id ] ) ? $supplier_id : '',
			);
		}
		update_option( 'dda_bestellijst_order', array( 'items' => $items, 'updated' => time() ), false );
		wp_send_json_success( array( 'items' => $items ) );
	}

	if ( 'bulk-low' === $operation ) {
		$on_list = array();
		foreach ( dda_ordering_order()['items'] as $item ) {
			$on_list[ $item['product_id'] ] = true;
		}
		$suppliers = array();
		foreach ( dda_ordering_supplier_options() as $supplier ) {
			$suppliers[ $supplier['id'] ] = true;
		}
		$items = dda_ordering_order()['items'];
		$added = 0;
		foreach ( dda_ordering_low_products() as $product ) {
			if ( isset( $on_list[ $product['product_id'] ] ) ) {
				continue;
			}
			$items[] = array(
				'product_id' => $product['product_id'],
				'quantity' => $product['quantity'],
				'status' => 'open',
				'supplier_id' => isset( $suppliers[ $product['supplier_id'] ] ) ? $product['supplier_id'] : '',
			);
			$on_list[ $product['product_id'] ] = true;
			$added++;
		}
		if ( $added ) {
			update_option( 'dda_bestellijst_order', array( 'items' => $items, 'updated' => time() ), false );
		}
		wp_send_json_success( array(
			'added' => $added,
			'items' => dda_ordering_items_full(),
			'low_count' => 0,
		) );
	}

	if ( 'clear' === $operation ) {
		$scope = sanitize_key( $_POST['scope'] ?? 'received' );
		$items = dda_ordering_order()['items'];
		$before = count( $items );
		if ( 'received' === $scope ) {
			$items = array_values( array_filter( $items, static function ( $item ) {
				return 'received' !== $item['status'];
			} ) );
		} elseif ( 'all' === $scope ) {
			$items = array();
		} else {
			wp_send_json_error( array( 'message' => 'Onbekende opruimactie.' ), 400 );
		}
		update_option( 'dda_bestellijst_order', array( 'items' => $items, 'updated' => time() ), false );
		wp_send_json_success( array(
			'removed' => $before - count( $items ),
			'items' => dda_ordering_items_full(),
			'low_count' => dda_ordering_low_new_count(),
		) );
	}

	if ( 'export' === $operation ) {
		$supplier = isset( $_POST['supplier'] ) ? sanitize_text_field( wp_unslash( $_POST['supplier'] ) ) : '';
		$items = dda_ordering_items_full();
		if ( '' !== $supplier ) {
			$items = array_values( array_filter( $items, static function ( $item ) use ( $supplier ) {
				return $item['supplier_id'] === $supplier;
			} ) );
		}
		$lines = array( 'Product;SKU;Aantal;Leverancier;Status;Voorraad' );
		foreach ( $items as $item ) {
			$lines[] = implode( ';', array(
				'"' . str_replace( '"', '""', $item['name'] ) . '"',
				'"' . str_replace( '"', '""', $item['sku'] ) . '"',
				(string) $item['quantity'],
				'"' . str_replace( '"', '""', $item['supplier'] ) . '"',
				$item['status_label'],
				$item['stock'],
			) );
		}
		$slug = '' === $supplier ? '' : sanitize_title( dda_ordering_supplier_name( $supplier ) );
		wp_send_json_success( array(
			'csv' => implode( "\r\n", $lines ),
			'filename' => ( '' === $slug ? 'bestellijst' : 'bestelbon-' . $slug ) . '-' . wp_date( 'Y-m-d' ) . '.csv',
		) );
	}

	wp_send_json_error( array( 'message' => 'Onbekende actie.' ), 400 );
}
add_action( 'wp_ajax_dda_ordering', 'dda_ordering_ajax' );

function dda_ordering_product_columns( $columns ) {
	$columns['dda_supplier'] = 'Leverancier';
	return $columns;
}
add_filter( 'manage_edit-product_columns', 'dda_ordering_product_columns' );

function dda_ordering_product_column( $column, $post_id ) {
	if ( 'dda_supplier' !== $column ) {
		return;
	}
	$id = (string) get_post_meta( $post_id, '_dda_supplier', true );
	echo esc_html( dda_ordering_supplier_name( $id ) ?: '-' );
}
add_action( 'manage_product_posts_custom_column', 'dda_ordering_product_column', 10, 2 );

function dda_ordering_product_field() {
	global $post;
	$id = (string) get_post_meta( $post->ID, '_dda_supplier', true );
	echo '<p class="form-field dda_supplier_field"><label for="dda_supplier">Leverancier</label><select id="dda_supplier" name="dda_supplier" style="width:50%"><option value="">Geen</option>';
	foreach ( dda_ordering_supplier_options() as $supplier ) {
		echo '<option value="' . esc_attr( $supplier['id'] ) . '"' . selected( $id, $supplier['id'], false ) . '>' . esc_html( $supplier['name'] ) . '</option>';
	}
	echo '</select><span class="description">Wordt gebruikt door Bestelling voorbereiden.</span></p>';
}
add_action( 'woocommerce_product_options_general_product_data', 'dda_ordering_product_field' );

function dda_ordering_save_product( $post_id ) {
	if ( ! isset( $_POST['dda_supplier'] ) || ( defined( 'DOING_AUTOSAVE' ) && DOING_AUTOSAVE ) || ! current_user_can( 'edit_post', $post_id ) ) {
		return;
	}
	$suppliers = array();
	foreach ( dda_ordering_supplier_options() as $supplier ) {
		$suppliers[ $supplier['id'] ] = true;
	}
	$value = sanitize_text_field( wp_unslash( $_POST['dda_supplier'] ) );
	if ( isset( $suppliers[ $value ] ) ) {
		update_post_meta( $post_id, '_dda_supplier', $value );
	} else {
		delete_post_meta( $post_id, '_dda_supplier' );
	}
}
add_action( 'woocommerce_process_product_meta', 'dda_ordering_save_product' );
