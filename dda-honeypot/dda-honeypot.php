<?php
/**
 * Plugin Name: DDA - Honeypot
 * Description: Installeer een Project Honey Pot-honeypot op deze site, beheer de lokale configuratie en bekijk informatie via http:BL en handmatig bijgehouden statistieken.
 * Version: 1.1.4
 * Author: Deus Dust, Digital Dope Advisors
 * Author URI: https://www.DigitalDopeAdvisors.com
 * Plugin URI: https://github.com/Deus73
 * Requires PHP: 7.4
 */
defined( 'ABSPATH' ) || exit;

define( 'DDA_HONEYPOT_VERSION', '1.1.4' );
define( 'DDA_HONEYPOT_OPTION', 'dda_honeypot' );

function dda_honeypot_defaults() {
	return array(
		'name'             => '',
		'httpbl_key'       => '',
		'script_filename'  => '',
		'script_content'   => '',
		'installed_at'     => '',
		'installed_files'  => array(),
		'site_snippet'     => '',
		'snippet_enabled'  => 0,
		'snippet_hidden'   => 1,
		'quicklink_url'    => '',
		'stats_url'        => '',
		'stats'            => array(
			'harvesters'        => '',
			'spam_servers'      => '',
			'comment_spammers'  => '',
			'dictionary'        => '',
			'last_updated'      => '',
			'notes'             => '',
		),
	);
}

function dda_honeypot_data() {
	$data = get_option( DDA_HONEYPOT_OPTION, array() );
	$data = wp_parse_args( is_array( $data ) ? $data : array(), dda_honeypot_defaults() );
	$data['stats'] = wp_parse_args( is_array( $data['stats'] ) ? $data['stats'] : array(), dda_honeypot_defaults()['stats'] );
	foreach ( array( 'name', 'httpbl_key', 'script_filename', 'script_content', 'installed_at', 'site_snippet', 'quicklink_url', 'stats_url' ) as $key ) {
		$data[ $key ] = is_string( $data[ $key ] ) ? $data[ $key ] : '';
	}
	$data['installed_files'] = is_array( $data['installed_files'] ) ? array_values( array_filter( array_map( 'strval', $data['installed_files'] ) ) ) : array();
	$data['snippet_enabled'] = ! empty( $data['snippet_enabled'] ) ? 1 : 0;
	$data['snippet_hidden']  = isset( $data['snippet_hidden'] ) ? ( ! empty( $data['snippet_hidden'] ) ? 1 : 0 ) : 1;
	return $data;
}

function dda_honeypot_install_path( $filename = '' ) {
	$data = dda_honeypot_data();
	$filename = $filename ? $filename : $data['script_filename'];
	$filename = dda_honeypot_sanitize_filename( $filename );
	if ( '' === $filename ) {
		return '';
	}
	return trailingslashit( ABSPATH ) . $filename;
}

function dda_honeypot_install_url( $filename = '' ) {
	$data = dda_honeypot_data();
	$filename = $filename ? $filename : $data['script_filename'];
	$filename = dda_honeypot_sanitize_filename( $filename );
	if ( '' === $filename ) {
		return '';
	}
	return home_url( '/' . $filename );
}

function dda_honeypot_sanitize_filename( $filename ) {
	$filename = is_string( $filename ) ? trim( $filename ) : '';
	$filename = basename( str_replace( '\\', '/', $filename ) );
	if ( '' === $filename ) {
		return '';
	}
	if ( ! preg_match( '/\.php$/i', $filename ) ) {
		$filename .= '.php';
	}
	if ( ! preg_match( '/^[A-Za-z0-9._-]+\.php$/', $filename ) ) {
		return '';
	}
	return $filename;
}

function dda_honeypot_sanitize_package_filename( $filename ) {
	$filename = is_string( $filename ) ? trim( $filename ) : '';
	$filename = basename( str_replace( '\\', '/', $filename ) );
	if ( '' === $filename || '.' === $filename[0] ) {
		return '';
	}
	if ( ! preg_match( '/^[A-Za-z0-9._-]+\.(php|txt|html?)$/i', $filename ) ) {
		return '';
	}
	return $filename;
}

function dda_honeypot_menu() {
	add_management_page(
		'DDA - Honeypot',
		'DDA - Honeypot',
		'manage_options',
		'dda-honeypot',
		'dda_honeypot_render_page'
	);
}
add_action( 'admin_menu', 'dda_honeypot_menu' );

function dda_honeypot_handle_post() {
	if ( ! is_admin() || ! isset( $_POST['dda_honeypot_action'] ) ) {
		return;
	}
	if ( ! current_user_can( 'manage_options' ) ) {
		wp_die( esc_html__( 'Geen toegang.', 'dda-honeypot' ) );
	}
	check_admin_referer( 'dda_honeypot_save', 'dda_honeypot_nonce' );

	$action  = sanitize_key( wp_unslash( $_POST['dda_honeypot_action'] ) );
	$data    = dda_honeypot_data();
	$message = '';
	$type    = 'updated';

	if ( 'save' === $action ) {
		$data['name']            = isset( $_POST['name'] ) ? sanitize_text_field( wp_unslash( $_POST['name'] ) ) : '';
		$data['httpbl_key']      = isset( $_POST['httpbl_key'] ) ? sanitize_text_field( wp_unslash( $_POST['httpbl_key'] ) ) : '';
		$data['script_filename'] = isset( $_POST['script_filename'] ) ? dda_honeypot_sanitize_filename( wp_unslash( $_POST['script_filename'] ) ) : '';
		$data['script_content']  = isset( $_POST['script_content'] ) ? wp_unslash( $_POST['script_content'] ) : '';
		$data['site_snippet']    = isset( $_POST['site_snippet'] ) ? wp_unslash( $_POST['site_snippet'] ) : '';
		$data['snippet_enabled'] = ! empty( $_POST['snippet_enabled'] ) ? 1 : 0;
		$data['snippet_hidden']  = ! empty( $_POST['snippet_hidden'] ) ? 1 : 0;
		$data['quicklink_url']   = isset( $_POST['quicklink_url'] ) ? esc_url_raw( wp_unslash( $_POST['quicklink_url'] ) ) : '';
		$data['stats_url']       = isset( $_POST['stats_url'] ) ? esc_url_raw( wp_unslash( $_POST['stats_url'] ) ) : '';
		$stats = isset( $_POST['stats'] ) && is_array( $_POST['stats'] ) ? wp_unslash( $_POST['stats'] ) : array();
		$data['stats'] = array(
			'harvesters'       => isset( $stats['harvesters'] ) ? sanitize_text_field( $stats['harvesters'] ) : '',
			'spam_servers'     => isset( $stats['spam_servers'] ) ? sanitize_text_field( $stats['spam_servers'] ) : '',
			'comment_spammers' => isset( $stats['comment_spammers'] ) ? sanitize_text_field( $stats['comment_spammers'] ) : '',
			'dictionary'       => isset( $stats['dictionary'] ) ? sanitize_text_field( $stats['dictionary'] ) : '',
			'last_updated'     => isset( $stats['last_updated'] ) ? sanitize_text_field( $stats['last_updated'] ) : '',
			'notes'            => isset( $stats['notes'] ) ? sanitize_textarea_field( $stats['notes'] ) : '',
		);
		update_option( DDA_HONEYPOT_OPTION, $data, false );
		$message = 'Instellingen opgeslagen.';
	} elseif ( 'install' === $action ) {
		$data['script_filename'] = isset( $_POST['script_filename'] ) ? dda_honeypot_sanitize_filename( wp_unslash( $_POST['script_filename'] ) ) : $data['script_filename'];
		$data['script_content']  = isset( $_POST['script_content'] ) ? wp_unslash( $_POST['script_content'] ) : $data['script_content'];
		$path = dda_honeypot_install_path( $data['script_filename'] );
		if ( '' === $path ) {
			$message = 'Ongeldige bestandsnaam. Gebruik alleen letters, cijfers, punten, streepjes en eindig op .php.';
			$type    = 'error';
		} elseif ( '' === trim( $data['script_content'] ) ) {
			$message = 'Plak eerst de honeypot-scriptinhoud van Project Honey Pot.';
			$type    = 'error';
		} else {
			$written = file_put_contents( $path, $data['script_content'] );
			if ( false === $written ) {
				$message = 'Kon het honeypotbestand niet schrijven. Controleer de schrijfrechten van de site-root.';
				$type    = 'error';
			} else {
				$data['installed_at']    = current_time( 'mysql' );
				$data['installed_files'] = array_values( array_unique( array_merge( $data['installed_files'], array( $data['script_filename'] ) ) ) );
				update_option( DDA_HONEYPOT_OPTION, $data, false );
				$message = 'Honeypotbestand geïnstalleerd op: ' . dda_honeypot_install_url( $data['script_filename'] );
			}
		}
	} elseif ( 'upload_zip' === $action ) {
		if ( ! class_exists( 'ZipArchive' ) ) {
			$message = 'ZipArchive is niet beschikbaar op deze server. Upload de bestanden handmatig.';
			$type    = 'error';
		} elseif ( empty( $_FILES['honeypot_zip'] ) || ! isset( $_FILES['honeypot_zip']['tmp_name'] ) || UPLOAD_ERR_OK !== (int) $_FILES['honeypot_zip']['error'] ) {
			$message = 'Selecteer een geldig ZIP-bestand om te uploaden.';
			$type    = 'error';
		} else {
			$tmp  = $_FILES['honeypot_zip']['tmp_name'];
			$zip  = new ZipArchive();
			$open = $zip->open( $tmp );
			if ( true !== $open ) {
				$message = 'Kon het ZIP-bestand niet openen.';
				$type    = 'error';
			} else {
				$installed = array();
				$errors    = array();
				for ( $i = 0; $i < $zip->numFiles; $i++ ) {
					$name = $zip->getNameIndex( $i );
					if ( false === $name || substr( $name, -1 ) === '/' ) {
						continue;
					}
					$safe = dda_honeypot_sanitize_package_filename( $name );
					if ( '' === $safe ) {
						continue;
					}
					$stream = $zip->getStream( $name );
					if ( ! $stream ) {
						$errors[] = $safe;
						continue;
					}
					$contents = stream_get_contents( $stream );
					fclose( $stream );
					if ( false === $contents ) {
						$errors[] = $safe;
						continue;
					}
					if ( false === file_put_contents( trailingslashit( ABSPATH ) . $safe, $contents ) ) {
						$errors[] = $safe;
						continue;
					}
					$installed[] = $safe;
				}
				$zip->close();
				if ( empty( $installed ) ) {
					$message = 'Geen geldige honeypotbestanden (.php/.txt/.html) gevonden in het ZIP-bestand.';
					$type    = 'error';
				} else {
					$data['installed_files'] = array_values( array_unique( array_merge( $data['installed_files'], $installed ) ) );
					// Kies als primaire honeypot het .php-bestand dat niet phpot_settings.php is.
					$primary = '';
					foreach ( $installed as $file ) {
						if ( preg_match( '/\.php$/i', $file ) && 'phpot_settings.php' !== strtolower( $file ) ) {
							$primary = $file;
							break;
						}
					}
					if ( '' === $primary ) {
						foreach ( $installed as $file ) {
							if ( preg_match( '/\.php$/i', $file ) ) {
								$primary = $file;
								break;
							}
						}
					}
					if ( '' !== $primary ) {
						$data['script_filename'] = $primary;
					}
					$data['installed_at'] = current_time( 'mysql' );
					update_option( DDA_HONEYPOT_OPTION, $data, false );
					$message = 'Geïnstalleerd: ' . implode( ', ', $installed ) . '.';
					if ( ! empty( $errors ) ) {
						$message .= ' Kon niet schrijven: ' . implode( ', ', $errors ) . '.';
						$type = 'error';
					}
				}
			}
		}
	} elseif ( 'remove_file' === $action ) {
		$target = isset( $_POST['remove_file'] ) ? dda_honeypot_sanitize_package_filename( wp_unslash( $_POST['remove_file'] ) ) : '';
		if ( '' === $target ) {
			$message = 'Ongeldig bestand.';
			$type    = 'error';
		} else {
			$path = trailingslashit( ABSPATH ) . $target;
			if ( file_exists( $path ) ) {
				if ( @unlink( $path ) ) {
					$message = 'Bestand verwijderd: ' . $target . '.';
				} else {
					$message = 'Kon bestand niet verwijderen: ' . $target . '. Controleer de schrijfrechten.';
					$type    = 'error';
				}
			} else {
				$message = 'Bestand niet gevonden op server: ' . $target . '.';
			}
			$data['installed_files'] = array_values( array_filter( $data['installed_files'], function( $file ) use ( $target ) {
				return dda_honeypot_sanitize_package_filename( $file ) !== $target;
			} ) );
			if ( dda_honeypot_sanitize_filename( $data['script_filename'] ) === $target || $data['script_filename'] === $target ) {
				$data['script_filename'] = '';
				$data['script_content']  = '';
			}
			if ( empty( $data['installed_files'] ) && '' === $data['script_filename'] ) {
				$data['installed_at'] = '';
			}
			update_option( DDA_HONEYPOT_OPTION, $data, false );
		}
	} elseif ( 'remove' === $action ) {
		$files   = array();
		$primary = dda_honeypot_sanitize_filename( $data['script_filename'] );
		if ( '' !== $primary ) {
			$files[] = $primary;
		}
		foreach ( $data['installed_files'] as $file ) {
			$safe = dda_honeypot_sanitize_package_filename( $file );
			if ( '' !== $safe ) {
				$files[] = $safe;
			}
		}
		$files   = array_values( array_unique( $files ) );
		$removed = array();
		$failed  = array();
		foreach ( $files as $file ) {
			$path = trailingslashit( ABSPATH ) . $file;
			if ( file_exists( $path ) ) {
				if ( @unlink( $path ) ) {
					$removed[] = $file;
				} else {
					$failed[] = $file;
				}
			}
		}
		$data['installed_at']    = '';
		$data['installed_files'] = array();
		$data['script_filename'] = '';
		update_option( DDA_HONEYPOT_OPTION, $data, false );
		if ( ! empty( $failed ) ) {
			$message = 'Sommige bestanden konden niet worden verwijderd: ' . implode( ', ', $failed ) . '.';
			$type    = 'error';
		} elseif ( ! empty( $removed ) ) {
			$message = 'Geïnstalleerde honeypotbestanden verwijderd: ' . implode( ', ', $removed ) . '.';
		} else {
			$message = 'Er waren geen geïnstalleerde honeypotbestanden gevonden.';
		}
	}

	set_transient( 'dda_honeypot_notice_' . get_current_user_id(), array( 'message' => $message, 'type' => $type ), 30 );
	wp_safe_redirect( admin_url( 'tools.php?page=dda-honeypot&tab=' . dda_honeypot_current_tab() ) );
	exit;
}
add_action( 'admin_init', 'dda_honeypot_handle_post' );

function dda_honeypot_output_snippet() {
	if ( is_admin() || is_feed() || is_robots() || is_trackback() ) {
		return;
	}
	$data = dda_honeypot_data();
	if ( empty( $data['snippet_enabled'] ) || '' === trim( $data['site_snippet'] ) ) {
		return;
	}
	$snippet = $data['site_snippet'];
	if ( ! empty( $data['snippet_hidden'] ) ) {
		$snippet = '<span style="position:absolute;left:-10000px;top:auto;width:1px;height:1px;overflow:hidden" aria-hidden="true">' . $snippet . '</span>';
	}
	echo "\n<!-- DDA - Honeypot -->\n" . $snippet . "\n";
}
add_action( 'wp_footer', 'dda_honeypot_output_snippet', 99 );

function dda_honeypot_current_tab() {
	$tab = isset( $_REQUEST['tab'] ) ? sanitize_key( wp_unslash( $_REQUEST['tab'] ) ) : 'config';
	$allowed = array( 'config', 'httpbl', 'stats' );
	return in_array( $tab, $allowed, true ) ? $tab : 'config';
}

function dda_honeypot_reverse_ip( $ip ) {
	$ip = trim( $ip );
	if ( filter_var( $ip, FILTER_VALIDATE_IP, FILTER_FLAG_IPV4 ) ) {
		return implode( '.', array_reverse( explode( '.', $ip ) ) );
	}
	return '';
}

function dda_honeypot_httpbl_lookup( $ip, $key ) {
	$reversed = dda_honeypot_reverse_ip( $ip );
	$key = strtolower( trim( $key ) );
	if ( '' === $reversed || '' === $key ) {
		return array( 'error' => 'Voer een geldige IPv4-adres en http:BL access key in.' );
	}
	$host = $key . '.' . $reversed . '.dnsbl.httpbl.org';
	$resolved = gethostbyname( $host );
	if ( $resolved === $host ) {
		return array( 'status' => 'clean', 'host' => $host, 'message' => 'Geen vermelding gevonden (NXDOMAIN). Het IP is niet recent als verdacht gemeld in http:BL.' );
	}
	$parts = array_map( 'intval', explode( '.', $resolved ) );
	if ( count( $parts ) !== 4 || $parts[0] !== 127 ) {
		return array( 'error' => 'Onverwacht antwoord: ' . esc_html( $resolved ) );
	}
	$days   = $parts[1];
	$score  = $parts[2];
	$type   = $parts[3];
	$result = array(
		'status'  => 'listed',
		'host'    => $host,
		'raw'     => $resolved,
		'days'    => $days,
		'score'   => $score,
		'type'    => $type,
		'labels'  => array(),
		'engine'  => '',
	);

	if ( 0 === $type ) {
		$engines = array(
			0 => 'Onbekend', 1 => 'AltaVista', 2 => 'Ask', 3 => 'Baidu', 4 => 'Excite',
			5 => 'Google', 6 => 'Looksmart', 7 => 'Lycos', 8 => 'MSN', 9 => 'Yahoo',
			10 => 'Cuil', 11 => 'InfoSeek', 12 => 'Overig',
		);
		$result['labels'][] = 'Zoekmachine';
		$result['engine']   = isset( $engines[ $score ] ) ? $engines[ $score ] : 'Onbekend';
	} else {
		if ( $type & 1 ) {
			$result['labels'][] = 'Verdacht';
		}
		if ( $type & 2 ) {
			$result['labels'][] = 'Harvester';
		}
		if ( $type & 4 ) {
			$result['labels'][] = 'Comment spammer';
		}
		if ( empty( $result['labels'] ) ) {
			$result['labels'][] = 'Gereserveerd/onbekend type (' . $type . ')';
		}
	}
	return $result;
}

function dda_honeypot_render_page() {
	if ( ! current_user_can( 'manage_options' ) ) {
		return;
	}
	$data = dda_honeypot_data();
	$tab  = dda_honeypot_current_tab();
	$notice = get_transient( 'dda_honeypot_notice_' . get_current_user_id() );
	if ( $notice ) {
		delete_transient( 'dda_honeypot_notice_' . get_current_user_id() );
	}
	$lookup = null;
	if ( 'httpbl' === $tab && isset( $_POST['dda_httpbl_lookup'] ) ) {
		check_admin_referer( 'dda_honeypot_lookup', 'dda_honeypot_lookup_nonce' );
		$ip  = isset( $_POST['lookup_ip'] ) ? sanitize_text_field( wp_unslash( $_POST['lookup_ip'] ) ) : '';
		$key = isset( $_POST['lookup_key'] ) ? sanitize_text_field( wp_unslash( $_POST['lookup_key'] ) ) : $data['httpbl_key'];
		$lookup = dda_honeypot_httpbl_lookup( $ip, $key );
	}
	$path = dda_honeypot_install_path();
	$exists = '' !== $path && file_exists( $path );
	?>
	<div class="wrap">
		<h1>DDA - Honeypot</h1>
		<p>Beheer een Project Honey Pot-honeypot op deze site. Maak de honeypot eerst aan in je <a href="https://www.projecthoneypot.org/" target="_blank" rel="noopener noreferrer">Project Honey Pot-account</a> en plak hier de ontvangen scriptinhoud om deze te installeren.</p>
		<?php if ( is_array( $notice ) && ! empty( $notice['message'] ) ) : ?>
			<div class="notice notice-<?php echo 'error' === $notice['type'] ? 'error' : 'success'; ?> is-dismissible"><p><?php echo esc_html( $notice['message'] ); ?></p></div>
		<?php endif; ?>

		<h2 class="nav-tab-wrapper">
			<a href="<?php echo esc_url( admin_url( 'tools.php?page=dda-honeypot&tab=config' ) ); ?>" class="nav-tab <?php echo 'config' === $tab ? 'nav-tab-active' : ''; ?>">Configuratie & installatie</a>
			<a href="<?php echo esc_url( admin_url( 'tools.php?page=dda-honeypot&tab=httpbl' ) ); ?>" class="nav-tab <?php echo 'httpbl' === $tab ? 'nav-tab-active' : ''; ?>">http:BL lookup</a>
			<a href="<?php echo esc_url( admin_url( 'tools.php?page=dda-honeypot&tab=stats' ) ); ?>" class="nav-tab <?php echo 'stats' === $tab ? 'nav-tab-active' : ''; ?>">Statistieken</a>
		</h2>

		<?php if ( 'config' === $tab ) : ?>
			<h2>Honeypotpakket uploaden (aanbevolen)</h2>
			<p>Upload hier het volledige, originele ZIP-pakket dat je van Project Honey Pot hebt gedownload. Je hoeft geen scriptinhoud te plakken of andere velden in te vullen: alleen het ZIP-bestand uploaden is voldoende. Alle bijgeleverde bestanden (zoals het honeypotscript en <code>phpot_settings.php</code>) worden ongewijzigd in de site-root geplaatst.</p>
			<p><strong>Welk formaat kiezen bij Project Honey Pot?</strong> Kies voor een standaard WordPress/PHP-hosting bij voorkeur <strong>PHP 7</strong> (of de PHP-variant die overeenkomt met de PHP-versie van je server). Dit is het meest direct te installeren op deze site. PHP 5 is verouderd, PHP 8 kan afhankelijk van het script zijn, en alternatieven zoals Python, Perl/mod_perl, ASP of ColdFusion vereisen specifieke serverondersteuning. Als je server meerdere talen ondersteunt, werkt PHP in de meeste gevallen het eenvoudigst.</p>
			<form method="post" enctype="multipart/form-data" action="<?php echo esc_url( admin_url( 'tools.php?page=dda-honeypot&tab=config' ) ); ?>">
				<?php wp_nonce_field( 'dda_honeypot_save', 'dda_honeypot_nonce' ); ?>
				<input type="hidden" name="tab" value="config" />
				<table class="form-table" role="presentation">
					<tr>
						<th scope="row"><label for="dda-honeypot-zip">ZIP-pakket</label></th>
						<td><input type="file" name="honeypot_zip" id="dda-honeypot-zip" accept=".zip" required /></td>
					</tr>
				</table>
				<p class="submit">
					<button type="submit" name="dda_honeypot_action" value="upload_zip" class="button button-primary">ZIP uploaden en installeren</button>
					<button type="submit" name="dda_honeypot_action" value="remove" class="button" onclick="return confirm('Alle geïnstalleerde honeypotbestanden verwijderen?');">Geïnstalleerde bestanden verwijderen</button>
				</p>
			</form>

			<hr />
			<h2>Handmatig (enkel script)</h2>
			<p>Gebruik dit alleen als je één los scriptbestand wilt plaatsen. Voor pakketten met extra bestanden (zoals <code>phpot_settings.php</code>) is de ZIP-upload hierboven nodig.</p>
			<form method="post" action="<?php echo esc_url( admin_url( 'tools.php?page=dda-honeypot&tab=config' ) ); ?>">
				<?php wp_nonce_field( 'dda_honeypot_save', 'dda_honeypot_nonce' ); ?>
				<input type="hidden" name="tab" value="config" />
				<table class="form-table" role="presentation">
					<tr>
						<th scope="row"><label for="dda-name">Naam/label</label></th>
						<td><input name="name" id="dda-name" type="text" class="regular-text" value="<?php echo esc_attr( $data['name'] ); ?>" /></td>
					</tr>
					<tr>
						<th scope="row"><label for="dda-httpbl-key">http:BL access key</label></th>
						<td>
							<input name="httpbl_key" id="dda-httpbl-key" type="text" class="regular-text" value="<?php echo esc_attr( $data['httpbl_key'] ); ?>" autocomplete="off" />
							<p class="description">12 tekens, te vinden in je Project Honey Pot-dashboard. Nodig voor http:BL-opzoekingen.</p>
						</td>
					</tr>
					<tr>
						<th scope="row"><label for="dda-filename">Bestandsnaam honeypot</label></th>
						<td>
							<input name="script_filename" id="dda-filename" type="text" class="regular-text" value="<?php echo esc_attr( $data['script_filename'] ); ?>" placeholder="bijv. my-honeypot.php" />
							<p class="description">Het script wordt in de site-root geplaatst. Gebruik de bestandsnaam/URL die je bij Project Honey Pot hebt ingesteld of wilt gebruiken.</p>
						</td>
					</tr>
					<tr>
						<th scope="row"><label for="dda-script">Honeypot-scriptinhoud</label></th>
						<td>
							<textarea name="script_content" id="dda-script" rows="14" class="large-text code"><?php echo esc_textarea( $data['script_content'] ); ?></textarea>
							<p class="description">Plak hier de volledige PHP-inhoud van het honeypotscript dat Project Honey Pot voor je heeft gegenereerd.</p>
						</td>
					</tr>
					<tr>
						<th scope="row"><label for="dda-site-snippet">Koppeling in de site (code/link)</label></th>
						<td>
							<textarea name="site_snippet" id="dda-site-snippet" rows="5" class="large-text code"><?php echo esc_textarea( $data['site_snippet'] ); ?></textarea>
							<p class="description">Plak hier de link- of HTML-code die Project Honey Pot vraagt op je site te plaatsen (bijv. een link naar je geïnstalleerde honeypot of een QuickLink-snippet), zodat spiders de honeypot kunnen vinden.</p>
							<label><input type="checkbox" name="snippet_enabled" value="1" <?php checked( ! empty( $data['snippet_enabled'] ) ); ?> /> Automatisch in de site-footer plaatsen (<code>wp_footer</code>)</label><br />
							<label><input type="checkbox" name="snippet_hidden" value="1" <?php checked( ! empty( $data['snippet_hidden'] ) ); ?> /> Verbergen voor bezoekers (aanbevolen): plaatst de code onzichtbaar in de pagina, maar wel in de HTML voor harvesters/spiders</label>
						</td>
					</tr>
					<tr>
						<th scope="row"><label for="dda-quicklink">QuickLink-URL (optioneel)</label></th>
						<td><input name="quicklink_url" id="dda-quicklink" type="url" class="regular-text" value="<?php echo esc_attr( $data['quicklink_url'] ); ?>" /></td>
					</tr>
					<tr>
						<th scope="row"><label for="dda-stats-url">Statistieken/dashboard-URL</label></th>
						<td><input name="stats_url" id="dda-stats-url" type="url" class="regular-text" value="<?php echo esc_attr( $data['stats_url'] ); ?>" placeholder="https://www.projecthoneypot.org/..." /></td>
					</tr>
				</table>
				<p class="submit">
					<button type="submit" name="dda_honeypot_action" value="save" class="button button-primary">Instellingen opslaan</button>
					<button type="submit" name="dda_honeypot_action" value="install" class="button">Opslaan en script installeren</button>
				</p>
			</form>

			<h2>Lokale informatie</h2>
			<table class="widefat striped" style="max-width:900px">
				<tbody>
					<tr><th>Naam</th><td><?php echo esc_html( $data['name'] ? $data['name'] : '—' ); ?></td></tr>
					<tr><th>Primair bestand</th><td><code><?php echo esc_html( $path ? $path : '—' ); ?></code></td></tr>
					<tr><th>Publieke URL</th><td><?php if ( $exists ) : ?><a href="<?php echo esc_url( dda_honeypot_install_url() ); ?>" target="_blank" rel="noopener noreferrer"><?php echo esc_html( dda_honeypot_install_url() ); ?></a><?php else : ?><?php echo esc_html( dda_honeypot_install_url() ? dda_honeypot_install_url() : '—' ); ?><?php endif; ?></td></tr>
					<tr><th>Primair bestand aanwezig</th><td><?php echo $exists ? '<span style="color:#16803c;font-weight:600">Ja</span>' : '<span style="color:#b32d2e;font-weight:600">Nee</span>'; ?></td></tr>
					<tr><th>Laatst geïnstalleerd</th><td><?php echo esc_html( $data['installed_at'] ? $data['installed_at'] : '—' ); ?></td></tr>
					<tr><th>Geïnstalleerde bestanden</th><td><?php
						$files = ! empty( $data['installed_files'] ) ? $data['installed_files'] : ( $data['script_filename'] ? array( $data['script_filename'] ) : array() );
						if ( empty( $files ) ) {
							echo '—';
						} else {
							echo '<ul style="margin:0">';
							foreach ( $files as $file ) {
								$safe = dda_honeypot_sanitize_package_filename( $file );
								if ( '' === $safe ) {
									continue;
								}
								$file_path = trailingslashit( ABSPATH ) . $safe;
								$ok = file_exists( $file_path );
								echo '<li><code>' . esc_html( $safe ) . '</code> ' . ( $ok ? '<span style="color:#16803c">aanwezig</span>' : '<span style="color:#b32d2e">ontbreekt</span>' );
								if ( $ok && preg_match( '/\.php$/i', $safe ) ) {
									echo ' — <a href="' . esc_url( home_url( '/' . $safe ) ) . '" target="_blank" rel="noopener noreferrer">openen</a>';
								}
								echo ' <form method="post" action="' . esc_url( admin_url( 'tools.php?page=dda-honeypot&tab=config' ) ) . '" style="display:inline;margin-left:8px">';
								wp_nonce_field( 'dda_honeypot_save', 'dda_honeypot_nonce' );
								echo '<input type="hidden" name="tab" value="config" /><input type="hidden" name="dda_honeypot_action" value="remove_file" /><input type="hidden" name="remove_file" value="' . esc_attr( $safe ) . '" />';
								echo '<button type="submit" class="button button-small" onclick="return confirm(\'Bestand ' . esc_js( $safe ) . ' verwijderen?\');">Verwijderen</button></form>';
								echo '</li>';
							}
							echo '</ul>';
						}
					?></td></tr>
					<tr><th>QuickLink</th><td><?php echo $data['quicklink_url'] ? '<a href="' . esc_url( $data['quicklink_url'] ) . '" target="_blank" rel="noopener noreferrer">' . esc_html( $data['quicklink_url'] ) . '</a>' : '—'; ?></td></tr>
					<tr><th>http:BL key ingesteld</th><td><?php echo $data['httpbl_key'] ? 'Ja' : 'Nee'; ?></td></tr>
				</tbody>
			</table>

		<?php elseif ( 'httpbl' === $tab ) : ?>
			<p>Zoek de reputatie van een IPv4-adres op via de Project Honey Pot http:BL DNS-service. Hiervoor is een geldige http:BL access key nodig.</p>
			<form method="post" action="<?php echo esc_url( admin_url( 'tools.php?page=dda-honeypot&tab=httpbl' ) ); ?>">
				<?php wp_nonce_field( 'dda_honeypot_lookup', 'dda_honeypot_lookup_nonce' ); ?>
				<input type="hidden" name="tab" value="httpbl" />
				<table class="form-table" role="presentation">
					<tr>
						<th scope="row"><label for="lookup-ip">IP-adres (IPv4)</label></th>
						<td><input name="lookup_ip" id="lookup-ip" type="text" class="regular-text" value="<?php echo isset( $_POST['lookup_ip'] ) ? esc_attr( sanitize_text_field( wp_unslash( $_POST['lookup_ip'] ) ) ) : ''; ?>" placeholder="bijv. 127.1.1.5" /></td>
					</tr>
					<tr>
						<th scope="row"><label for="lookup-key">http:BL access key</label></th>
						<td><input name="lookup_key" id="lookup-key" type="text" class="regular-text" value="<?php echo esc_attr( isset( $_POST['lookup_key'] ) ? sanitize_text_field( wp_unslash( $_POST['lookup_key'] ) ) : $data['httpbl_key'] ); ?>" autocomplete="off" /></td>
					</tr>
				</table>
				<p><button type="submit" name="dda_httpbl_lookup" value="1" class="button button-primary">Opzoeken</button></p>
			</form>

			<?php if ( is_array( $lookup ) ) : ?>
				<h2>Resultaat</h2>
				<?php if ( ! empty( $lookup['error'] ) ) : ?>
					<div class="notice notice-error"><p><?php echo esc_html( $lookup['error'] ); ?></p></div>
				<?php elseif ( 'clean' === $lookup['status'] ) : ?>
					<div class="notice notice-success"><p><?php echo esc_html( $lookup['message'] ); ?></p></div>
					<p><strong>Query:</strong> <code><?php echo esc_html( $lookup['host'] ); ?></code></p>
				<?php else : ?>
					<table class="widefat striped" style="max-width:900px">
						<tbody>
							<tr><th>Query</th><td><code><?php echo esc_html( $lookup['host'] ); ?></code></td></tr>
							<tr><th>Ruwe respons</th><td><code><?php echo esc_html( $lookup['raw'] ); ?></code></td></tr>
							<tr><th>Type</th><td><?php echo esc_html( implode( ', ', $lookup['labels'] ) ); ?></td></tr>
							<?php if ( $lookup['engine'] ) : ?>
								<tr><th>Zoekmachine</th><td><?php echo esc_html( $lookup['engine'] ); ?></td></tr>
							<?php else : ?>
								<tr><th>Dagen sinds activiteit</th><td><?php echo esc_html( (string) $lookup['days'] ); ?></td></tr>
								<tr><th>Threat score</th><td><?php echo esc_html( (string) $lookup['score'] ); ?></td></tr>
							<?php endif; ?>
						</tbody>
					</table>
				<?php endif; ?>
			<?php endif; ?>

		<?php elseif ( 'stats' === $tab ) : ?>
			<p>Project Honey Pot biedt geen openbare API voor persoonlijke honeypotstatistieken. Houd hier je belangrijkste cijfers bij of open je dashboard op Project Honey Pot.</p>
			<?php if ( $data['stats_url'] ) : ?>
				<p><a class="button" href="<?php echo esc_url( $data['stats_url'] ); ?>" target="_blank" rel="noopener noreferrer">Open statistieken/dashboard</a></p>
			<?php endif; ?>
			<form method="post" action="<?php echo esc_url( admin_url( 'tools.php?page=dda-honeypot&tab=stats' ) ); ?>">
				<?php wp_nonce_field( 'dda_honeypot_save', 'dda_honeypot_nonce' ); ?>
				<input type="hidden" name="dda_honeypot_action" value="save" />
				<input type="hidden" name="tab" value="stats" />
				<input type="hidden" name="name" value="<?php echo esc_attr( $data['name'] ); ?>" />
				<input type="hidden" name="httpbl_key" value="<?php echo esc_attr( $data['httpbl_key'] ); ?>" />
				<input type="hidden" name="script_filename" value="<?php echo esc_attr( $data['script_filename'] ); ?>" />
				<input type="hidden" name="quicklink_url" value="<?php echo esc_attr( $data['quicklink_url'] ); ?>" />
				<input type="hidden" name="stats_url" value="<?php echo esc_attr( $data['stats_url'] ); ?>" />
				<textarea name="script_content" style="display:none"><?php echo esc_textarea( $data['script_content'] ); ?></textarea>
				<table class="form-table" role="presentation">
					<tr><th scope="row"><label for="st-harvesters">Harvesters</label></th><td><input id="st-harvesters" name="stats[harvesters]" type="text" class="regular-text" value="<?php echo esc_attr( $data['stats']['harvesters'] ); ?>" /></td></tr>
					<tr><th scope="row"><label for="st-spam">Spamservers</label></th><td><input id="st-spam" name="stats[spam_servers]" type="text" class="regular-text" value="<?php echo esc_attr( $data['stats']['spam_servers'] ); ?>" /></td></tr>
					<tr><th scope="row"><label for="st-comment">Comment spammers</label></th><td><input id="st-comment" name="stats[comment_spammers]" type="text" class="regular-text" value="<?php echo esc_attr( $data['stats']['comment_spammers'] ); ?>" /></td></tr>
					<tr><th scope="row"><label for="st-dict">Dictionary attackers</label></th><td><input id="st-dict" name="stats[dictionary]" type="text" class="regular-text" value="<?php echo esc_attr( $data['stats']['dictionary'] ); ?>" /></td></tr>
					<tr><th scope="row"><label for="st-updated">Laatst bijgewerkt</label></th><td><input id="st-updated" name="stats[last_updated]" type="text" class="regular-text" value="<?php echo esc_attr( $data['stats']['last_updated'] ); ?>" placeholder="bijv. 2026-11-15" /></td></tr>
					<tr><th scope="row"><label for="st-notes">Notities</label></th><td><textarea id="st-notes" name="stats[notes]" rows="5" class="large-text"><?php echo esc_textarea( $data['stats']['notes'] ); ?></textarea></td></tr>
				</table>
				<p><button type="submit" class="button button-primary">Statistieken opslaan</button></p>
			</form>

			<h2>Overzicht</h2>
			<table class="widefat striped" style="max-width:900px">
				<tbody>
					<tr><th>Honeypot</th><td><?php echo esc_html( $data['name'] ? $data['name'] : '—' ); ?></td></tr>
					<tr><th>Geïnstalleerde URL</th><td><?php echo esc_html( dda_honeypot_install_url() ? dda_honeypot_install_url() : '—' ); ?></td></tr>
					<tr><th>Harvesters</th><td><?php echo esc_html( $data['stats']['harvesters'] ? $data['stats']['harvesters'] : '—' ); ?></td></tr>
					<tr><th>Spamservers</th><td><?php echo esc_html( $data['stats']['spam_servers'] ? $data['stats']['spam_servers'] : '—' ); ?></td></tr>
					<tr><th>Comment spammers</th><td><?php echo esc_html( $data['stats']['comment_spammers'] ? $data['stats']['comment_spammers'] : '—' ); ?></td></tr>
					<tr><th>Dictionary attackers</th><td><?php echo esc_html( $data['stats']['dictionary'] ? $data['stats']['dictionary'] : '—' ); ?></td></tr>
					<tr><th>Laatst bijgewerkt</th><td><?php echo esc_html( $data['stats']['last_updated'] ? $data['stats']['last_updated'] : '—' ); ?></td></tr>
					<tr><th>Notities</th><td><?php echo $data['stats']['notes'] ? nl2br( esc_html( $data['stats']['notes'] ) ) : '—'; ?></td></tr>
				</tbody>
			</table>
		<?php endif; ?>
	</div>
	<?php
}
