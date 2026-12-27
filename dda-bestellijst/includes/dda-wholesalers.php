<?php
defined( 'ABSPATH' ) || exit;

function dda_wholesalers_allowed() {
	return current_user_can( 'manage_options' ) || current_user_can( 'manage_woocommerce' );
}

function dda_wholesalers_crypt( $value, $decrypt = false ) {
	$key = hash( 'sha256', wp_salt( 'auth' ), true );
	if ( $decrypt ) {
		$bytes = base64_decode( $value, true );
		if ( false === $bytes || strlen( $bytes ) < 28 ) {
			throw new RuntimeException( 'Ongeldige inloggegevens.' );
		}
		$result = openssl_decrypt( substr( $bytes, 28 ), 'aes-256-gcm', $key, OPENSSL_RAW_DATA, substr( $bytes, 0, 12 ), substr( $bytes, 12, 16 ) );
	} else {
		$iv = random_bytes( 12 );
		$result = openssl_encrypt( $value, 'aes-256-gcm', $key, OPENSSL_RAW_DATA, $iv, $tag );
		if ( false !== $result ) {
			return base64_encode( $iv . $tag . $result );
		}
	}
	if ( false === $result ) {
		throw new RuntimeException( 'Inloggegevens konden niet worden verwerkt.' );
	}
	return $result;
}

function dda_wholesalers_rows() {
	$data = dda_bestellijst_data();
	return array_values( $data['wholesalers'] );
}

function dda_wholesalers_public( $rows ) {
	return array_map( static function ( $row, $index ) {
		return array(
			'id' => isset( $row['id'] ) ? $row['id'] : 'legacy-' . $index,
			'name' => $row['name'] ?? '', 'site' => $row['site'] ?? '', 'login' => $row['login'] ?? '',
			'has_user' => ! empty( $row['user_secret'] ), 'has_password' => ! empty( $row['password_secret'] ),
		);
	}, $rows, array_keys( $rows ) );
}

function dda_wholesalers_render() {
	echo '<section class="dda-order-column dda-wholesalers-column"><h3>Groothandels</h3>';
	if ( ! dda_wholesalers_allowed() ) {
		echo '<p>Groothandels zijn beschikbaar voor winkelbeheerders.</p></section>';
		return;
	}
	$rows = dda_wholesalers_rows();
	echo '<div id="dda-suppliers" data-nonce="' . esc_attr( wp_create_nonce( 'dda_suppliers' ) ) . '" data-revision="' . esc_attr( hash( 'sha256', wp_json_encode( $rows ) ) ) . '">';
	echo '<script type="application/json" class="dda-supplier-data">' . wp_json_encode( dda_wholesalers_public( $rows ), JSON_HEX_TAG | JSON_HEX_AMP | JSON_HEX_APOS | JSON_HEX_QUOT ) . '</script>';
	echo '<div class="dda-supplier-rows"></div>';
	echo '<div class="dda-supplier-actions"><button type="button" class="button" data-action="edit">Bewerken</button><button type="button" class="button" data-action="add">+ Groothandel</button><button type="button" class="button button-primary" data-action="save" hidden>Opslaan</button><button type="button" class="button" data-action="cancel" hidden>Annuleren</button></div>';
	echo '<p class="dda-supplier-status" role="status" aria-live="polite"></p>';
	echo '<p class="description">User en WW kopiëren de opgeslagen gegevens.</p></div></section>';
	$suppliers = dda_bestellijst_asset( 'assets/dda-suppliers.js' );
	wp_enqueue_script( 'dda-suppliers', $suppliers[0], array(), $suppliers[1], true );
}

function dda_wholesalers_ajax() {
	check_ajax_referer( 'dda_suppliers', 'nonce' );
	if ( ! dda_wholesalers_allowed() ) {
		wp_send_json_error( array( 'message' => 'Geen toegang tot groothandels.' ), 403 );
	}
	nocache_headers();
	$rows = dda_wholesalers_rows();
	$public = dda_wholesalers_public( $rows );
	$operation = sanitize_key( $_POST['operation'] ?? '' );
	try {
		if ( 'copy' === $operation ) {
			$id = sanitize_text_field( wp_unslash( $_POST['id'] ?? '' ) );
			$field = ( $_POST['field'] ?? '' ) === 'user' ? 'user_secret' : 'password_secret';
			foreach ( $public as $index => $row ) {
				if ( $row['id'] === $id && ! empty( $rows[ $index ][ $field ] ) ) {
					wp_send_json_success( array( 'value' => dda_wholesalers_crypt( $rows[ $index ][ $field ], true ) ) );
				}
			}
			wp_send_json_error( array( 'message' => 'Nog geen inloggegevens opgeslagen.' ), 404 );
		}
		if ( 'save' !== $operation ) {
			wp_send_json_error( array( 'message' => 'Onbekende actie.' ), 400 );
		}
		if ( ! hash_equals( hash( 'sha256', wp_json_encode( $rows ) ), (string) ( $_POST['revision'] ?? '' ) ) ) {
			wp_send_json_error( array( 'message' => 'De lijst is elders gewijzigd. Herlaad het dashboard voor je opnieuw bewerkt.' ), 409 );
		}
		$input = json_decode( wp_unslash( $_POST['rows'] ?? '' ), true );
		if ( ! is_array( $input ) || count( $input ) > 100 ) {
			wp_send_json_error( array( 'message' => 'Ongeldige groothandelslijst.' ), 400 );
		}
		$existing = array();
		foreach ( $public as $index => $row ) {
			$existing[ $row['id'] ] = $rows[ $index ];
		}
		$saved = array();
		$seen = array();
		foreach ( $input as $item ) {
			if ( ! is_array( $item ) || ! is_string( $item['name'] ?? null ) || '' === trim( $item['name'] ) ) {
				throw new RuntimeException( 'Vul bij iedere groothandel een naam in.' );
			}
			$id = sanitize_text_field( $item['id'] ?? '' );
			if ( isset( $seen[ $id ] ) ) {
				throw new RuntimeException( 'Dubbele groothandel. Herlaad de pagina.' );
			}
			$seen[ $id ] = true;
			$row = $existing[ $id ] ?? array();
			$row['id'] = isset( $existing[ $id ] ) ? $id : wp_generate_uuid4();
			$row['name'] = sanitize_text_field( $item['name'] );
			foreach ( array( 'site', 'login' ) as $field ) {
				$value = $item[ $field ] ?? '';
				if ( ! is_string( $value ) || ( '' !== $value && ! preg_match( '~^https?://[^\s/]+~i', $value ) ) ) {
					throw new RuntimeException( 'Gebruik een volledige website-URL met https:// of http://.' );
				}
				$row[ $field ] = esc_url_raw( $value, array( 'https', 'http' ) );
			}
			foreach ( array( 'user', 'password' ) as $field ) {
				$value = $item[ $field ] ?? '';
				if ( ! is_string( $value ) || strlen( $value ) > 4096 ) {
					throw new RuntimeException( 'Ongeldige inloggegevens.' );
				}
				if ( ! empty( $item['clear_credentials'] ) ) {
					unset( $row[ $field . '_secret' ] );
				} elseif ( '' !== $value ) {
					$row[ $field . '_secret' ] = dda_wholesalers_crypt( $value );
				}
			}
			$saved[] = $row;
		}
		$data = dda_bestellijst_data();
		$data['wholesalers'] = $saved;
		if ( ! update_option( 'dda_bestellijst', $data, false ) && dda_wholesalers_rows() !== $saved ) {
			throw new RuntimeException( 'Opslaan mislukt. Probeer opnieuw.' );
		}
		wp_send_json_success( array( 'rows' => dda_wholesalers_public( $saved ), 'revision' => hash( 'sha256', wp_json_encode( $saved ) ) ) );
	} catch ( Throwable $error ) {
		wp_send_json_error( array( 'message' => $error->getMessage() ), 400 );
	}
}
add_action( 'wp_ajax_dda_suppliers', 'dda_wholesalers_ajax' );
