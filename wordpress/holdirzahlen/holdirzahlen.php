<?php
/**
 * Plugin Name: HolDirZahlen
 * Description: Zählt Downloads der Apps aus HolDirApps und liefert Downloads und Sterne-Durchschnitt für Webseite und Store-App. Zählt je Anschluss und App höchstens einmal am Tag, ohne IP-Adressen zu speichern.
 * Version: 1.0.0
 * Author: OneBerlin Media
 */
defined( 'ABSPATH' ) || exit;

/** Echte Downloads aus der Zeit vor diesem Zähler: Summe der GitHub-Releases am 28.12.2026. Andere Apps wurden vorher nicht gezählt. */
const HDZ_START = array( 'klangblick' => 87 );
const HDZ_KATALOG = 'https://raw.githubusercontent.com/mbverlagberlin-afk/eigener-app-store-auf-webseite/main/katalog/apps.json';

/** App-Kennung => Kennung bei den Bewertungen. Der Katalog wird stündlich geholt, sonst gilt der letzte Stand. */
function hdz_apps() {
	$apps = get_transient( 'hdz_apps' );
	if ( is_array( $apps ) ) {
		return $apps;
	}
	$apps = array();
	$r    = wp_remote_get( HDZ_KATALOG, array( 'timeout' => 8 ) );
	$j    = 200 === wp_remote_retrieve_response_code( $r ) ? json_decode( wp_remote_retrieve_body( $r ), true ) : null;
	foreach ( (array) ( $j['apps'] ?? array() ) as $a ) {
		if ( preg_match( '/^[a-z0-9]{2,40}$/', $a['id'] ?? '' ) ) {
			$apps[ $a['id'] ] = sanitize_key( $a['bewertung'] ?? $a['id'] );
		}
	}
	if ( $apps ) {
		update_option( 'hdz_apps_letzte', $apps, false );
	} else {
		$apps = (array) get_option( 'hdz_apps_letzte', array() );
	}
	$apps['holdirapps'] = 'holdirapps';
	set_transient( 'hdz_apps', $apps, $j ? HOUR_IN_SECONDS : 5 * MINUTE_IN_SECONDS );
	return $apps;
}

function hdz_sterne( $kennung ) {
	$q = new WP_REST_Request( 'GET', '/oneberlin-apps/v1/reviews' );
	$q->set_query_params( array( 'app' => $kennung ) );
	$a = rest_do_request( $q );
	$d = $a->is_error() ? array() : json_decode( wp_json_encode( $a->get_data() ), true );
	return array( (int) ( $d['count'] ?? 0 ), (float) ( $d['avg'] ?? 0 ) );
}

function hdz_zahlen() {
	$z = get_transient( 'hdz_zahlen' );
	if ( ! is_array( $z ) ) {
		$z = array();
		foreach ( hdz_apps() as $id => $kennung ) {
			list( $n, $schnitt ) = hdz_sterne( $kennung );
			$z[ $id ] = array( 'bewertungen' => $n, 'sterne' => $schnitt );
		}
		set_transient( 'hdz_zahlen', $z, MINUTE_IN_SECONDS );
	}
	global $wpdb;
	$da = $wpdb->get_results( "SELECT option_name, option_value FROM $wpdb->options WHERE option_name LIKE 'hdzahl\\_%'", OBJECT_K );
	foreach ( $z as $id => $x ) {
		$z[ $id ]['downloads'] = ( HDZ_START[ $id ] ?? 0 ) + (int) ( $da[ "hdzahl_$id" ]->option_value ?? 0 );
	}
	$r = new WP_REST_Response( array( 'apps' => (object) $z ) );
	$r->header( 'Cache-Control', 'no-store' );
	return $r;
}

function hdz_geholt( WP_REST_Request $q ) {
	$id = (string) $q['app'];
	if ( ! isset( hdz_apps()[ $id ] ) ) {
		return new WP_Error( 'unbekannt', 'Diese App gibt es nicht.', array( 'status' => 404 ) );
	}
	// Nur ein Prüfwert, der sich täglich ändert und nicht zurückgerechnet werden kann
	$sperre = 'hdz_' . substr( hash_hmac( 'sha256', $id . '|' . gmdate( 'Y-m-d' ) . '|' . ( $_SERVER['REMOTE_ADDR'] ?? '' ), wp_salt() ), 0, 32 );
	if ( ! get_transient( $sperre ) ) {
		set_transient( $sperre, 1, DAY_IN_SECONDS );
		global $wpdb;
		// In einem Schritt, damit gleichzeitige Downloads nicht verloren gehen
		$wpdb->query( $wpdb->prepare( "INSERT INTO $wpdb->options (option_name, option_value, autoload) VALUES (%s, '1', 'off') ON DUPLICATE KEY UPDATE option_value = option_value + 1", "hdzahl_$id" ) );
	}
	return array( 'ok' => true );
}

add_action( 'rest_api_init', function () {
	register_rest_route( 'holdirapps/v1', '/zahlen', array( 'methods' => 'GET', 'callback' => 'hdz_zahlen', 'permission_callback' => '__return_true' ) );
	register_rest_route( 'holdirapps/v1', '/geholt', array(
		'methods'             => 'POST',
		'callback'            => 'hdz_geholt',
		'permission_callback' => '__return_true',
		'args'                => array( 'app' => array( 'required' => true, 'type' => 'string', 'pattern' => '^[a-z0-9]{2,40}$' ) ),
	) );
} );
