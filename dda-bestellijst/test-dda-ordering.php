<?php
if ( ! defined( 'DOING_AJAX' ) ) { define( 'DOING_AJAX', true ); }
add_filter( 'pre_option_dda_bestellijst_order', static function () { return $GLOBALS['dda_test_order'] ?? array(); } );
add_filter( 'pre_update_option_dda_bestellijst_order', static function ( $value, $old ) { $GLOBALS['dda_test_order'] = $value; return $old; }, 10, 2 );
add_filter( 'wp_die_ajax_handler', static function () { return static function () { throw new RuntimeException( 'test-response' ); }; } );
$admins = get_users( array( 'role' => 'administrator', 'number' => 1 ) );
wp_set_current_user( $admins[0]->ID );
$GLOBALS['dda_test_nonce'] = wp_create_nonce( 'dda_ordering' );
function test_request( $values ) {
	$_POST = wp_slash( array_merge( array( 'nonce' => $GLOBALS['dda_test_nonce'] ), $values ) );
	$_REQUEST = $_POST;
	ob_start();
	try { dda_ordering_ajax(); } catch ( RuntimeException $e ) {
		if ( 'test-response' !== $e->getMessage() ) { throw $e; }
	}
	$output = ob_get_clean();
	$suffix = '{"success":false,"data":{"message":"test-response"}}';
	if ( substr( $output, -strlen( $suffix ) ) === $suffix ) { $output = substr( $output, 0, -strlen( $suffix ) ); }
	return json_decode( $output, true );
}
function test_assert( $condition, $label ) {
	if ( ! $condition ) { throw new RuntimeException( $label ); }
}
$products = wc_get_products( array( 'status' => 'publish', 'limit' => 3, 'return' => 'objects' ) );
test_assert( count( $products ) >= 2, 'Need at least two published products' );
$first = $products[0]->get_id();
$second = $products[1]->get_id();
$result = test_request( array( 'operation' => 'save', 'items' => wp_json_encode( array(
	array( 'product_id' => $first, 'quantity' => 3, 'status' => 'ordered', 'supplier_id' => 'unknown' ),
	array( 'product_id' => $second, 'quantity' => 0, 'status' => 'open', 'supplier_id' => '' ),
) ) ) );
test_assert( $result['success'], 'Save failed' );
test_assert( count( $result['data']['items'] ) === 2, 'Item count mismatch' );
test_assert( (int) $result['data']['items'][0]['quantity'] === 3, 'Quantity not stored' );
test_assert( $result['data']['items'][0]['status'] === 'ordered', 'Status not stored' );
test_assert( '' === $result['data']['items'][0]['supplier_id'], 'Unknown supplier accepted' );
test_assert( (int) $result['data']['items'][1]['quantity'] === 1, 'Zero quantity coerced wrong' );
test_assert( isset( $GLOBALS['dda_test_order']['items'][0]['product_id'] ), 'Option not written' );
$result = test_request( array( 'operation' => 'list' ) );
test_assert( $result['success'] && count( $result['data']['items'] ) === 2, 'List mismatch' );
test_assert( '' !== $result['data']['items'][0]['name'], 'Item name missing' );
test_assert( ! empty( $result['data']['statuses'] ) && ! empty( $result['data']['suppliers'] ), 'Options missing' );
$result = test_request( array( 'operation' => 'products', 'search' => $products[0]->get_name(), 'stock' => '', 'supplier' => '' ) );
test_assert( $result['success'] && count( $result['data']['products'] ) >= 1, 'Search found nothing' );
test_assert( (string) $result['data']['products'][0]['id'] === (string) $first, 'Search result mismatch' );
$result = test_request( array( 'operation' => 'products', 'search' => '', 'stock' => 'out', 'supplier' => '' ) );
test_assert( $result['success'], 'Out-of-stock filter crashed' );
foreach ( $result['data']['products'] as $product ) {
	test_assert( (float) $product['stock'] <= 0, 'Out filter leaked: ' . $product['name'] );
}
$result = test_request( array( 'operation' => 'export' ) );
test_assert( $result['success'] && strpos( $result['data']['csv'], $products[0]->get_name() ) !== false, 'Export missing product' );
test_assert( strpos( $result['data']['csv'], 'Besteld' ) !== false, 'Export missing status label' );
test_assert( substr_count( $result['data']['csv'], "\r\n" ) === 2, 'Export row count mismatch' );
$result = test_request( array( 'operation' => 'save', 'items' => wp_json_encode( array(
	array( 'product_id' => $first, 'quantity' => 1 ),
	array( 'product_id' => $first, 'quantity' => 2 ),
) ) ) );
test_assert( ! $result['success'], 'Duplicate accepted' );
$result = test_request( array( 'operation' => 'save', 'items' => wp_json_encode( array( array( 'product_id' => 999999999, 'quantity' => 1 ) ) ) ) );
test_assert( ! $result['success'], 'Unknown product accepted' );
wp_set_current_user( 0 );
$GLOBALS['dda_test_nonce'] = wp_create_nonce( 'dda_ordering' );
$result = test_request( array( 'operation' => 'list' ) );
test_assert( ! $result['success'], 'Anonymous list accepted' );
update_post_meta( $first, '_dda_supplier', 'bogus' );
test_assert( '-' === trim( dda_ordering_product_column_output( $first ) ), 'Bogus supplier name leaked' );
delete_post_meta( $first, '_dda_supplier' );
echo "PASS: ordering save/list/search/out-filter/export/duplicate/unknown/anonymous + supplier column. No permanent data writes.\n";
function dda_ordering_product_column_output( $post_id ) {
	ob_start();
	dda_ordering_product_column( 'dda_supplier', $post_id );
	return ob_get_clean();
}
