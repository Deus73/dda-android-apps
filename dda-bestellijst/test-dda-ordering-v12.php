<?php
if ( ! defined( 'DOING_AJAX' ) ) {
	define( 'DOING_AJAX', true );
}
add_filter( 'pre_option_dda_bestellijst_order', static function () {
	return $GLOBALS['dda_test_order'] ?? array();
} );
add_filter( 'pre_update_option_dda_bestellijst_order', static function ( $value, $old ) {
	$GLOBALS['dda_test_order'] = $value;
	return $old;
}, 10, 2 );
add_filter( 'wp_die_ajax_handler', static function () {
	return static function () {
		throw new RuntimeException( 'test-response' );
	};
} );

$admins = get_users( array( 'role' => 'administrator', 'number' => 1 ) );
wp_set_current_user( $admins[0]->ID );
$GLOBALS['dda_test_nonce'] = wp_create_nonce( 'dda_ordering' );

function test_request( $values ) {
	$_POST = wp_slash( array_merge( array( 'nonce' => $GLOBALS['dda_test_nonce'] ), $values ) );
	$_REQUEST = $_POST;
	ob_start();
	try {
		dda_ordering_ajax();
	} catch ( RuntimeException $e ) {
		if ( 'test-response' !== $e->getMessage() ) {
			throw $e;
		}
	}
	$output = ob_get_clean();
	$suffix = '{"success":false,"data":{"message":"test-response"}}';
	if ( substr( $output, -strlen( $suffix ) ) === $suffix ) {
		$output = substr( $output, 0, -strlen( $suffix ) );
	}
	return json_decode( $output, true );
}

function test_assert( $condition, $label ) {
	if ( ! $condition ) {
		throw new RuntimeException( $label );
	}
}

function test_print( $args ) {
	$_GET = $args;
	ob_start();
	dda_ordering_print_view();
	return ob_get_clean();
}

$products = wc_get_products( array( 'status' => 'publish', 'limit' => 2, 'return' => 'objects' ) );
test_assert( count( $products ) >= 2, 'Need two published products' );
$first = $products[0]->get_id();
$second = $products[1]->get_id();

$result = test_request( array( 'operation' => 'list' ) );
test_assert( $result['success'], 'List failed' );
test_assert( isset( $result['data']['low_count'], $result['data']['threshold'] ), 'List misses low_count/threshold' );
test_assert( 0 === $result['data']['low_count'] || count( dda_ordering_low_products() ) >= $result['data']['low_count'], 'Low count exceeds available products' );

$GLOBALS['dda_test_order'] = array( 'items' => array() );
$result = test_request( array( 'operation' => 'bulk-low' ) );
test_assert( $result['success'], 'Bulk-low failed' );
$low = dda_ordering_low_products();
test_assert( $result['data']['added'] === count( $low ), 'Bulk added count mismatch' );
test_assert( count( $result['data']['items'] ) === count( $low ), 'Bulk item count mismatch' );
foreach ( $result['data']['items'] as $item ) {
	test_assert( $item['quantity'] >= 1, 'Bulk quantity below one' );
	test_assert( 'open' === $item['status'], 'Bulk status not open' );
}
$result = test_request( array( 'operation' => 'bulk-low' ) );
test_assert( 0 === $result['data']['added'], 'Bulk-low duplicated items' );
test_assert( 0 === $result['data']['low_count'], 'Low count not cleared after bulk' );

$GLOBALS['dda_test_order'] = array( 'items' => array() );
$result = test_request( array( 'operation' => 'save', 'items' => wp_json_encode( array(
	array( 'product_id' => $first, 'quantity' => 2, 'status' => 'received', 'supplier_id' => '' ),
	array( 'product_id' => $second, 'quantity' => 4, 'status' => 'ordered', 'supplier_id' => '' ),
) ) ) );
test_assert( $result['success'], 'Save for clear test failed' );

$result = test_request( array( 'operation' => 'list' ) );
$bon = test_print( array() );
test_assert( substr_count( $bon, '<section class="dda-bon-group">' ) === 1, 'Print should show one supplier group' );
test_assert( strpos( $bon, $products[0]->get_name() ) !== false || strpos( $bon, $products[1]->get_name() ) !== false, 'Print misses products' );
test_assert( strpos( $bon, 'id="dda-bon-print"' ) !== false, 'Print button missing' );

$result = test_request( array( 'operation' => 'export', 'supplier' => '' ) );
test_assert( $result['success'], 'Export all failed' );
test_assert( strpos( $result['data']['filename'], 'bestellijst-' ) === 0, 'Export filename wrong' );
test_assert( substr_count( $result['data']['csv'], "\r\n" ) === 2, 'Export row count mismatch' );

$result = test_request( array( 'operation' => 'export', 'supplier' => 'does-not-exist' ) );
test_assert( $result['success'], 'Export for unknown supplier failed' );
test_assert( substr_count( $result['data']['csv'], "\r\n" ) === 0, 'Unknown supplier export should be empty' );

$result = test_request( array( 'operation' => 'clear', 'scope' => 'received' ) );
test_assert( $result['success'], 'Clear received failed' );
test_assert( 1 === $result['data']['removed'], 'Clear removed wrong count' );
test_assert( count( $result['data']['items'] ) === 1, 'Clear left wrong item count' );
test_assert( 'ordered' === $result['data']['items'][0]['status'], 'Clear removed the wrong item' );

$result = test_request( array( 'operation' => 'clear', 'scope' => 'nonsense' ) );
test_assert( ! $result['success'], 'Invalid clear scope accepted' );

$result = test_request( array( 'operation' => 'clear', 'scope' => 'all' ) );
test_assert( $result['success'] && 0 === count( $result['data']['items'] ), 'Clear all failed' );
test_assert( 1 === $result['data']['removed'], 'Clear all removed wrong count' );

$GLOBALS['dda_test_order'] = array(
	'items' => array(
		array( 'product_id' => $first, 'quantity' => 1, 'status' => 'open', 'supplier_id' => 'legacy-missing' ),
		array( 'product_id' => $second, 'quantity' => 1, 'status' => 'open', 'supplier_id' => '' ),
	),
);
$result = test_request( array( 'operation' => 'list' ) );
test_assert( $result['success'] && 2 === count( $result['data']['items'] ), 'List lost items with unknown supplier' );
test_assert( '' === $result['data']['items'][0]['supplier'] || '' === $result['data']['items'][1]['supplier'], 'Unknown supplier should fall back to empty name' );

wp_set_current_user( 0 );
$GLOBALS['dda_test_nonce'] = wp_create_nonce( 'dda_ordering' );
$result = test_request( array( 'operation' => 'bulk-low' ) );
test_assert( ! $result['success'], 'Anonymous bulk-low accepted' );
$result = test_request( array( 'operation' => 'clear', 'scope' => 'all' ) );
test_assert( ! $result['success'], 'Anonymous clear accepted' );

echo "PASS: v1.2 list/bulk-low/clear/export per leverancier/printbon/anoniem. Geen data in de database geschreven.\n";
