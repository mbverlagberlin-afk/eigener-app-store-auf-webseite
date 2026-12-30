<?php
/**
 * Plugin Name: AppVorkoster
 * Description: Tester für neue Apps: Anmeldung mit Bestätigung per E-Mail, Tester-Datenbank, E-Mail-Liste für die Google Play Console und Einladungen. Shortcode [appvorkoster], eingebaut in OneBerlinApps (/app-store/#app-test). Verwaltung im Hauptmenü „AppVorkoster“.
 * Version: 1.2.1
 * Author: OneBerlin Media
 * Requires PHP: 7.4
 */
defined( 'ABSPATH' ) || exit;

const AVK_VERSION     = '1.2.1';
const AVK_NAME        = 'AppVorkoster';
const AVK_ABSENDER    = 'OneBerlinApps'; // So heißt der Test für Besucher.
const AVK_TESTER      = 12; // Google: so viele Tester ...
const AVK_TAGE        = 14; // ... so viele Tage am Stück.
const AVK_JE_KLICK    = 40; // Einladungen pro Klick, damit die Seite nicht abbricht.
const AVK_EINWILLIGUNG = 'Ich bin mindestens 16 Jahre alt und einverstanden, dass OneBerlinMedia meine Angaben speichert, meine E-Mail-Adresse für die Freischaltung in die Google Play Console einträgt und mir E-Mails zu den gewählten App-Tests schickt. Das kann ich jederzeit mit einem Klick beenden.';

function avk_t( $n ) { global $wpdb; return $wpdb->prefix . 'avk_' . $n; }
function avk_jetzt() { return gmdate( 'Y-m-d H:i:s' ); }
function avk_datum( $d ) { return $d ? get_date_from_gmt( $d, 'd.m.Y' ) : '–'; }

/* ---------- Einrichtung ---------- */

function avk_einrichten() {
	if ( get_option( 'avk_version' ) === AVK_VERSION ) { return; }
	global $wpdb;
	require_once ABSPATH . 'wp-admin/includes/upgrade.php';
	$c = $wpdb->get_charset_collate();
	dbDelta( 'CREATE TABLE ' . avk_t( 'tester' ) . " (
  id bigint(20) unsigned NOT NULL AUTO_INCREMENT,
  email varchar(190) NOT NULL,
  name varchar(60) NOT NULL DEFAULT '',
  einwilligung text NOT NULL,
  angemeldet datetime NOT NULL,
  mail datetime DEFAULT NULL,
  bestaetigt datetime DEFAULT NULL,
  PRIMARY KEY  (id),
  UNIQUE KEY email (email)
) $c;" );
	dbDelta( 'CREATE TABLE ' . avk_t( 'teilnahme' ) . " (
  id bigint(20) unsigned NOT NULL AUTO_INCREMENT,
  tester bigint(20) unsigned NOT NULL,
  app varchar(40) NOT NULL,
  exportiert datetime DEFAULT NULL,
  eingeladen datetime DEFAULT NULL,
  dabei datetime DEFAULT NULL,
  PRIMARY KEY  (id),
  UNIQUE KEY tester_app (tester,app)
) $c;" );
	add_option( 'avk_geheim', wp_generate_password( 48, false ), '', false );
	add_option( 'avk_apps', array(
		'klangblick'    => array( 'name' => 'OneBerlinMusic', 'paket' => 'de.onemultimedia.onestream', 'text' => 'Radio, Musik und Hörbücher', 'sucht' => 1, 'live' => 0 ),
		'schuldenblick' => array( 'name' => 'Schuldenblick', 'paket' => 'de.onemultimedia.schulden', 'text' => 'Schulden im Überblick', 'sucht' => 1, 'live' => 0 ),
		'zaehlerheld'   => array( 'name' => 'Zählerheld', 'paket' => 'de.onemultimedia.oneenergie', 'text' => 'Energieverbrauch im Blick', 'sucht' => 1, 'live' => 0 ),
		'zechkumpel'    => array( 'name' => 'Zechkumpel', 'paket' => 'de.zechkumpel.app', 'text' => 'Dein Bierdeckel fürs Handy', 'sucht' => 1, 'live' => 0 ),
	), '', false );
	// Blitzputz steckt in Rundumheld Mobil und sucht keine Tester mehr. Bestehende Anmeldungen bleiben.
	$apps = avk_apps();
	if ( version_compare( (string) get_option( 'avk_version', '0' ), '1.0.1', '<' ) && ! empty( $apps['blitzputz']['sucht'] ) ) {
		$apps['blitzputz']['sucht'] = 0;
		update_option( 'avk_apps', $apps, false );
	}
	if ( ! wp_next_scheduled( 'avk_taeglich' ) ) { wp_schedule_event( time() + 3600, 'daily', 'avk_taeglich' ); }
	update_option( 'avk_version', AVK_VERSION );
}
register_activation_hook( __FILE__, 'avk_einrichten' );
add_action( 'init', 'avk_einrichten' );
register_deactivation_hook( __FILE__, function () { wp_clear_scheduled_hook( 'avk_taeglich' ); delete_option( 'avk_version' ); } );

// Wer nicht bestätigt, wird nach 7 Tagen gelöscht.
add_action( 'avk_taeglich', function () {
	global $wpdb;
	$ids = $wpdb->get_col( $wpdb->prepare( 'SELECT id FROM ' . avk_t( 'tester' ) . ' WHERE bestaetigt IS NULL AND angemeldet < %s', gmdate( 'Y-m-d H:i:s', time() - 7 * DAY_IN_SECONDS ) ) );
	foreach ( $ids as $id ) { avk_loeschen( $id ); }
} );

function avk_apps( $nur_suchende = false ) {
	$a = (array) get_option( 'avk_apps', array() );
	// Gespeicherter alter Name; auch E-Mails und die Handy-App sollen den neuen zeigen.
	if ( 'Klangblick' === ( $a['klangblick']['name'] ?? '' ) ) { $a['klangblick']['name'] = 'OneBerlinMusic'; }
	return $nur_suchende ? array_filter( $a, function ( $x ) { return ! empty( $x['sucht'] ); } ) : $a;
}
function avk_testlink( $app ) { return 'https://play.google.com/apps/testing/' . rawurlencode( $app['paket'] ); }

/* ---------- Tester ---------- */

function avk_tester( $wert, $feld = 'id' ) {
	global $wpdb;
	return $wpdb->get_row( $wpdb->prepare( 'SELECT * FROM ' . avk_t( 'tester' ) . ( 'email' === $feld ? ' WHERE email = %s' : ' WHERE id = %d' ), $wert ) );
}
function avk_teilnahmen( $id ) {
	global $wpdb;
	return $wpdb->get_results( $wpdb->prepare( 'SELECT app, exportiert, eingeladen, dabei FROM ' . avk_t( 'teilnahme' ) . ' WHERE tester = %d', $id ), OBJECT_K );
}
function avk_loeschen( $id ) {
	global $wpdb;
	$wpdb->delete( avk_t( 'teilnahme' ), array( 'tester' => $id ), '%d' );
	$wpdb->delete( avk_t( 'tester' ), array( 'id' => $id ), '%d' );
}
/** Auswahl setzen. Laufende Tests bleiben unverändert, abgewählte fallen weg. */
function avk_auswahl( $id, $wahl ) {
	global $wpdb;
	$da = avk_teilnahmen( $id );
	foreach ( array_keys( avk_apps() ) as $k ) {
		if ( in_array( $k, $wahl, true ) && ! isset( $da[ $k ] ) ) {
			$wpdb->insert( avk_t( 'teilnahme' ), array( 'tester' => $id, 'app' => $k ), array( '%d', '%s' ) );
		} elseif ( ! in_array( $k, $wahl, true ) && isset( $da[ $k ] ) ) {
			$wpdb->delete( avk_t( 'teilnahme' ), array( 'tester' => $id, 'app' => $k ), array( '%d', '%s' ) );
		}
	}
}
function avk_schluessel( $t ) { return $t->id . '-' . substr( hash_hmac( 'sha256', $t->id . '|' . $t->email . '|' . $t->angemeldet, (string) get_option( 'avk_geheim' ) ), 0, 40 ); }
function avk_link( $t ) { return add_query_arg( 'vorkoster', avk_schluessel( $t ), home_url( '/' ) ); }

function avk_mail( $t, $betreff, $absaetze, $knopf, $ziel ) {
	$h = '<div style="font:16px/1.6 Arial,sans-serif;color:#1A1D20;max-width:560px"><p style="font-size:20px;font-weight:bold;color:#0F4C5C">' . AVK_ABSENDER . '</p><p>Hallo' . ( $t->name ? ' ' . esc_html( $t->name ) : '' ) . ',</p>';
	foreach ( $absaetze as $a ) { $h .= '<p>' . $a . '</p>'; }
	$h .= '<p style="margin:26px 0"><a href="' . esc_url( $ziel ) . '" style="background:#E36414;color:#1A1D20;padding:14px 24px;border-radius:8px;text-decoration:none;font-weight:bold">' . esc_html( $knopf ) . '</a></p>'
		. '<p style="font-size:13px;color:#47585c">Klappt der Knopf nicht, öffne diese Adresse:<br>' . esc_html( $ziel ) . '</p>'
		. '<p style="font-size:13px;color:#47585c">' . AVK_ABSENDER . ' ist ein Angebot von OneBerlinMedia. ' . ( $t->bestaetigt ? '<a href="' . esc_url( avk_link( $t ) ) . '">Apps ändern oder abmelden</a> · ' : 'Du hast dich nicht angemeldet? Dann ignoriere diese E-Mail, die Angaben werden nach 7 Tagen gelöscht. ' ) . '<a href="' . esc_url( home_url( '/impressum/' ) ) . '">Impressum</a></p></div>';
	$von = function () { return AVK_ABSENDER; };
	add_filter( 'wp_mail_from_name', $von, 99 );
	$ok = wp_mail( $t->email, $betreff, $h, array( 'Content-Type: text/html; charset=UTF-8' ) );
	remove_filter( 'wp_mail_from_name', $von, 99 );
	return $ok;
}

/* ---------- Anmeldung ---------- */

add_action( 'rest_api_init', function () {
	register_rest_route( 'appvorkoster/v1', '/anmelden', array( 'methods' => 'POST', 'permission_callback' => '__return_true', 'callback' => 'avk_anmelden' ) );
	// Für die App OneBerlinApps: welche Apps gerade Tester suchen.
	register_rest_route( 'appvorkoster/v1', '/apps', array( 'methods' => 'GET', 'permission_callback' => '__return_true', 'callback' => function () {
		$l = array();
		foreach ( avk_apps( true ) as $k => $a ) { $l[] = array( 'id' => (string) $k, 'name' => $a['name'], 'text' => $a['text'] ); }
		return array( 'apps' => $l, 'einwilligung' => AVK_EINWILLIGUNG );
	} ) );
} );

function avk_anmelden( WP_REST_Request $r ) {
	global $wpdb;
	$gut = array( 'ok' => true, 'text' => 'Fast geschafft! Schau in dein Postfach und bestätige deine Anmeldung. Nichts da? Sieh auch im Spam-Ordner nach.' );
	$nein = function ( $t, $c = 400 ) { return new WP_REST_Response( array( 'ok' => false, 'text' => $t ), $c ); };
	if ( '' !== (string) $r['website'] ) { return $gut; } // Falle für Bots
	$email = is_string( $r['email'] ) ? strtolower( sanitize_email( $r['email'] ) ) : '';
	$name  = is_string( $r['name'] ) ? mb_substr( sanitize_text_field( $r['name'] ), 0, 40 ) : '';
	if ( preg_match( '~https?:|www\.|[<>/]~i', $name ) ) { $name = ''; }
	$wahl = array_values( array_intersect( array_keys( avk_apps( true ) ), array_filter( (array) $r['apps'], 'is_string' ) ) );
	if ( ! is_email( $email ) || strlen( $email ) > 190 ) { return $nein( 'Bitte gib eine gültige E-Mail-Adresse ein.' ); }
	if ( ! $wahl ) { return $nein( 'Bitte wähle mindestens eine App aus.' ); }
	if ( true !== $r['einwilligung'] ) { return $nein( 'Bitte bestätige noch das Kästchen zur Einwilligung.' ); }

	$k = 'avk_ip_' . substr( hash_hmac( 'sha256', $_SERVER['REMOTE_ADDR'] ?? '', (string) get_option( 'avk_geheim' ) ), 0, 32 );
	$n = (int) get_transient( $k );
	if ( $n >= 8 ) { return $nein( 'Das waren zu viele Versuche. Bitte probiere es in einer Stunde noch einmal.', 429 ); }
	set_transient( $k, $n + 1, HOUR_IN_SECONDS );

	$t = avk_tester( $email, 'email' );
	// Höchstens eine E-Mail alle 10 Minuten an dieselbe Adresse. Die Antwort verrät nicht, ob es sie schon gibt.
	if ( $t && $t->mail && strtotime( $t->mail . ' UTC' ) > time() - 600 ) { return $gut; }
	if ( $t && $t->bestaetigt ) {
		$ok = avk_mail( $t, 'Du bist schon dabei', array( 'du bist bereits als Tester angemeldet. Über den Knopf siehst du deine Tests und kannst weitere Apps auswählen.' ), 'Meine Tests ansehen', avk_link( $t ) );
	} else {
		if ( $t ) {
			$wpdb->update( avk_t( 'tester' ), array( 'name' => $name, 'einwilligung' => AVK_EINWILLIGUNG ), array( 'id' => $t->id ) );
		} else {
			$wpdb->insert( avk_t( 'tester' ), array( 'email' => $email, 'name' => $name, 'einwilligung' => AVK_EINWILLIGUNG, 'angemeldet' => avk_jetzt() ) );
		}
		$t = avk_tester( $email, 'email' );
		if ( ! $t ) { return $nein( 'Das hat leider nicht geklappt. Bitte versuche es später noch einmal.', 500 ); }
		avk_auswahl( $t->id, $wahl );
		$ok = avk_mail( $t, 'Bitte bestätige deine Anmeldung', array( 'schön, dass du neue Apps vor allen anderen testen möchtest. Bestätige bitte noch, dass das deine E-Mail-Adresse ist.' ), 'Anmeldung bestätigen', avk_link( $t ) );
	}
	if ( ! $ok ) { return $nein( 'Die E-Mail konnte nicht verschickt werden. Bitte versuche es später noch einmal.', 500 ); }
	$wpdb->update( avk_t( 'tester' ), array( 'mail' => avk_jetzt() ), array( 'id' => $t->id ) );
	return $gut;
}

add_shortcode( 'appvorkoster', function () {
	$apps = avk_apps( true );
	if ( ! $apps ) { return '<p>Zurzeit suchen wir keine Tester. Schau bald wieder vorbei.</p>'; }
	$u = wp_get_current_user();
	ob_start(); ?>
<form class="avk" novalidate data-ziel="<?php echo esc_url( rest_url( 'appvorkoster/v1/anmelden' ) ); ?>">
<style>html body .avk.avk.avk{max-width:620px;margin:0;display:grid;gap:22px;font:16px/1.5 Inter,system-ui,sans-serif;color:#1A1D20}html body .avk.avk.avk *{box-sizing:border-box}html body .avk.avk.avk fieldset{border:0;margin:0;padding:0;min-width:0}html body .avk.avk.avk legend,html body .avk.avk.avk .l{display:block;font-weight:500;margin:0 0 8px;padding:0;font-size:16px}html body .avk.avk.avk small{display:block;color:#47585c;font-size:14px;margin-top:6px;font-weight:400}html body .avk.avk.avk input[type=text],html body .avk.avk.avk input[type=email]{width:100%;height:50px;border:1px solid #80868b;border-radius:8px;padding:0 14px;font:inherit;background:#fff;color:#1A1D20}html body .avk.avk.avk .w{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,240px),1fr));gap:10px}html body .avk.avk.avk .c{display:flex;gap:12px;align-items:flex-start;cursor:pointer;font-weight:400}html body .avk.avk.avk .w .c{border:1px solid #cfdcd8;border-radius:12px;padding:13px 14px;background:#fff}html body .avk.avk.avk .w .c:has(:checked){border-color:#0F4C5C;background:#E2ECE9}html body .avk.avk.avk input[type=checkbox]{display:block;width:22px;height:22px;margin:1px 0 0;padding:0;flex:none;accent-color:#0F4C5C}html body .avk.avk.avk .c b{display:block;font-weight:500}html body .avk.avk.avk .c span span{font-size:14px;color:#47585c}html body .avk.avk.avk .e{font-size:15px}html body .avk.avk.avk button{min-height:48px;border:0;border-radius:8px;background:#E36414;color:#1A1D20;font:500 16px Inter,system-ui,sans-serif;padding:0 28px;cursor:pointer;justify-self:start}html body .avk.avk.avk button:hover{background:#f07a2c}html body .avk.avk.avk button:disabled{opacity:.6}html body .avk.avk.avk button[hidden]{display:none}html body .avk.avk.avk :focus-visible{outline:2px solid #0F4C5C;outline-offset:2px}html body .avk.avk.avk .m{margin:0;font-weight:500}html body .avk.avk.avk .m.f{color:#b3261e}html body .avk.avk.avk .m.g{background:#E2ECE9;color:#0F4C5C;border-radius:12px;padding:16px}html body .avk.avk.avk .m:empty{display:none}html body .avk.avk.avk .h{position:absolute;left:-9999px}html body .avk.avk.avk details{font-size:14px;color:#47585c}html body .avk.avk.avk summary{cursor:pointer;padding:8px 0;font-weight:500;color:#1A1D20}html body .avk.avk.avk details p{margin:0 0 10px;font-size:14px}@media(max-width:600px){html body .avk.avk.avk button{width:100%}}</style>
<fieldset><legend>Welche Apps möchtest du testen?</legend><div class="w">
<?php foreach ( $apps as $k => $a ) { ?><label class="c"><input type="checkbox" name="apps" value="<?php echo esc_attr( $k ); ?>"><span><b><?php echo esc_html( $a['name'] ); ?></b><span><?php echo esc_html( $a['text'] ); ?></span></span></label><?php } ?>
</div></fieldset>
<label><span class="l">E-Mail deines Google-Kontos</span><input type="email" name="email" autocomplete="email" required value="<?php echo esc_attr( $u->user_email ?? '' ); ?>"><small>Es muss die Adresse sein, mit der du auf dem Handy im Play Store angemeldet bist. Nur sie wird freigeschaltet.</small></label>
<label><span class="l">Vorname (freiwillig)</span><input type="text" name="name" maxlength="40" autocomplete="given-name"></label>
<label class="h" aria-hidden="true">Website <input type="text" name="website" tabindex="-1" autocomplete="off"></label>
<label class="c e"><input type="checkbox" name="einwilligung" required><span><?php echo esc_html( AVK_EINWILLIGUNG ); ?></span></label>
<details><summary>Was passiert mit meinen Daten?</summary>
<p>Gespeichert werden deine E-Mail-Adresse, dein Vorname (falls angegeben), die gewählten Apps, der Stand deiner Tests sowie Zeitpunkt und Text deiner Einwilligung. Rechtsgrundlage ist deine Einwilligung (Art. 6 Abs. 1 Buchst. a DSGVO).</p>
<p>Damit du die Testversion laden kannst, tragen wir deine E-Mail-Adresse in die Play Console von Google ein. Empfänger ist die Google Ireland Limited, dabei können Daten auch in die USA gelangen.</p>
<p>Gegen Missbrauch merken wir uns für eine Stunde eine verschlüsselte Kennung deiner IP-Adresse. Ohne Bestätigung löschen wir deine Anmeldung nach 7 Tagen. Sonst bleiben die Daten, bis du dich abmeldest. Der Link dazu steht in jeder E-Mail und löscht deine Daten bei uns sofort. Aus der Google-Liste entfernen wir dich beim nächsten Abgleich.</p>
<p>Verantwortlicher und deine Rechte: <a href="<?php echo esc_url( home_url( '/impressum/' ) ); ?>">Impressum</a> und <a href="<?php echo esc_url( get_privacy_policy_url() ?: home_url( '/datenschutz/' ) ); ?>">Datenschutzerklärung</a>.</p></details>
<p class="m" role="status" aria-live="polite"></p>
<button type="submit">Kostenlos als Tester anmelden</button>
<noscript>Für die Anmeldung muss JavaScript eingeschaltet sein.</noscript>
<script>(function(f){var m=f.querySelector('.m'),b=f.querySelector('button');f.addEventListener('submit',function(e){e.preventDefault();b.disabled=true;m.className='m';m.textContent='Einen Moment …';
fetch(f.dataset.ziel,{method:'POST',credentials:'omit',headers:{'Content-Type':'application/json'},body:JSON.stringify({email:f.email.value.trim(),name:f.elements.name.value,website:f.website.value,einwilligung:f.einwilligung.checked,apps:[].map.call(f.querySelectorAll('[name=apps]:checked'),function(x){return x.value})})}).then(function(r){return r.json()}).then(function(d){m.textContent=d.text||'Das hat leider nicht geklappt. Bitte versuche es später noch einmal.';m.className='m '+(d.ok?'g':'f');b.disabled=false;if(d.ok){b.hidden=true}}).catch(function(){m.textContent='Keine Verbindung. Bitte versuche es noch einmal.';m.className='m f';b.disabled=false})})})(document.currentScript.parentNode)</script>
</form>
<?php
	// Ohne Leerzeilen, damit WordPress keine Absätze in das Skript setzt.
	return preg_replace( '/\n+/', ' ', ob_get_clean() );
} );

/* ---------- Alte Adresse der Tester-Seite ---------- */

add_action( 'template_redirect', function () {
	$pfad = trim( (string) wp_parse_url( $_SERVER['REQUEST_URI'] ?? '', PHP_URL_PATH ), '/' );
	if ( ! in_array( $pfad, array( 'app-store/tester', 'app-store/tester/danke' ), true ) || is_preview() ) { return; }
	wp_safe_redirect( home_url( '/app-store/#app-test' ), 301 );
	exit;
}, -2000 );

/* ---------- Eigene Seite jedes Testers (Link aus der E-Mail) ---------- */

add_action( 'template_redirect', function () {
	if ( ! isset( $_GET['vorkoster'] ) ) { return; }
	global $wpdb;
	defined( 'DONOTCACHEPAGE' ) || define( 'DONOTCACHEPAGE', true );
	nocache_headers();
	header( 'X-Robots-Tag: noindex, nofollow' );
	header( 'Referrer-Policy: no-referrer' );
	$s = is_string( $_GET['vorkoster'] ) ? $_GET['vorkoster'] : '';
	$t = avk_tester( (int) $s );
	if ( ! $t || ! hash_equals( avk_schluessel( $t ), $s ) ) {
		status_header( 404 );
		avk_seite( 'Dieser Link gilt nicht mehr', '<p>Vielleicht hast du dich abgemeldet oder die Anmeldung wurde nicht rechtzeitig bestätigt.</p><p><a class="b" href="' . esc_url( home_url( '/app-store/#app-test' ) ) . '">Neu anmelden</a></p>' );
	}
	$meldung = '';
	// Geändert wird nur per Knopfdruck, denn Mailprogramme rufen Links manchmal von selbst auf.
	if ( 'POST' === $_SERVER['REQUEST_METHOD'] ) {
		$tun = isset( $_POST['tun'] ) && is_string( $_POST['tun'] ) ? $_POST['tun'] : '';
		if ( 'weg' === $tun ) {
			avk_loeschen( $t->id );
			avk_seite( 'Du bist abgemeldet', '<p>Deine Daten sind bei uns gelöscht. Aus der Google-Liste entfernen wir dich beim nächsten Abgleich. Danke, dass du dabei warst!</p>' );
		}
		if ( 'ja' === $tun && ! $t->bestaetigt ) {
			$wpdb->update( avk_t( 'tester' ), array( 'bestaetigt' => avk_jetzt() ), array( 'id' => $t->id ) );
		} elseif ( 'apps' === $tun && $t->bestaetigt ) {
			$wahl = array_filter( (array) ( $_POST['apps'] ?? array() ), 'is_string' );
			// Tests, die gerade keine neuen Tester suchen, stehen nicht zur Auswahl und bleiben deshalb.
			foreach ( avk_teilnahmen( $t->id ) as $k => $x ) { if ( empty( avk_apps()[ $k ]['sucht'] ) ) { $wahl[] = $k; } }
			avk_auswahl( $t->id, array_values( array_intersect( $wahl, array_merge( array_keys( avk_apps( true ) ), array_keys( avk_teilnahmen( $t->id ) ) ) ) ) );
		} elseif ( 0 === strpos( $tun, 'dabei-' ) ) {
			$wpdb->query( $wpdb->prepare( 'UPDATE ' . avk_t( 'teilnahme' ) . ' SET dabei = %s WHERE tester = %d AND app = %s AND eingeladen IS NOT NULL AND dabei IS NULL', avk_jetzt(), $t->id, substr( $tun, 6 ) ) );
		}
		wp_safe_redirect( add_query_arg( 'ok', '1', avk_link( $t ) ), 303 );
		exit;
	}
	if ( isset( $_GET['ok'] ) ) { $meldung = '<p class="g" role="status">Gespeichert.</p>'; }
	if ( ! $t->bestaetigt ) {
		avk_seite( 'Nur noch ein Klick', '<p>Bestätige, dass du als Tester dabei sein möchtest: <b>' . esc_html( $t->email ) . '</b></p><form method="post"><button class="b" name="tun" value="ja">Ja, ich bin dabei</button></form><form method="post"><button class="l" name="tun" value="weg">Nein, Angaben löschen</button></form>' );
	}
	$da = avk_teilnahmen( $t->id );
	$h  = $meldung . '<p>Du bist angemeldet mit <b>' . esc_html( $t->email ) . '</b>. Sobald ein Test startet, bekommst du eine Einladung per E-Mail.</p>';
	foreach ( avk_apps() as $k => $a ) {
		if ( ! isset( $da[ $k ] ) ) { continue; }
		$x  = $da[ $k ];
		$h .= '<section><h2>' . esc_html( $a['name'] ) . '</h2>';
		if ( ! $x->eingeladen ) {
			$h .= '<p>Der Test startet bald. Du musst nichts tun.</p>';
		} else {
			$h .= '<ol><li><a href="' . esc_url( avk_testlink( $a ) ) . '" target="_blank" rel="noopener">Testseite bei Google öffnen</a> und dort zustimmen, Tester zu werden.</li><li>Die App über den Link auf der Testseite aus dem Play Store installieren.</li><li>Mindestens ' . AVK_TAGE . ' Tage dabeibleiben und die App ab und zu benutzen.</li></ol>';
			$h .= $x->dabei ? '<p class="g">Du bist dabei seit ' . esc_html( avk_datum( $x->dabei ) ) . '. Danke!</p>' : '<form method="post"><button class="b" name="tun" value="dabei-' . esc_attr( $k ) . '">Erledigt, ich habe die App installiert</button></form>';
			$h .= '<p>Etwas aufgefallen? <a href="' . esc_url( home_url( '/kontakt/' ) ) . '">Rückmeldung schreiben</a></p>';
		}
		$h .= '</section>';
	}
	$h .= '<section><h2>Meine Apps ändern</h2><form method="post">';
	foreach ( avk_apps( true ) as $k => $a ) { $h .= '<label><input type="checkbox" name="apps[]" value="' . esc_attr( $k ) . '"' . checked( isset( $da[ $k ] ), true, false ) . '> ' . esc_html( $a['name'] ) . '</label>'; }
	$h .= '<button class="b z" name="tun" value="apps">Auswahl speichern</button></form></section><section><h2>Abmelden</h2><p>Beendet alle Tests und löscht deine Daten bei uns.</p><form method="post"><button class="b z" name="tun" value="weg">Abmelden und Daten löschen</button></form></section>';
	avk_seite( 'Deine App-Tests', $h );
}, 0 );

function avk_seite( $titel, $inhalt ) {
	header( 'Content-Type: text/html; charset=UTF-8' );
	echo '<!doctype html><html lang="de"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>' . esc_html( $titel ) . ' – ' . AVK_ABSENDER . '</title><style>*{box-sizing:border-box}body{margin:0;background:#fff;color:#1A1D20;font:17px/1.55 system-ui,sans-serif}header{border-bottom:1px solid #cfdcd8;padding:18px 20px}header a{color:#47585c;font-size:20px;font-weight:600;text-decoration:none}main{max-width:640px;margin:0 auto;padding:32px 20px 60px}h1{font-size:32px;line-height:1.15;margin:0 0 16px}h2{font-size:20px;margin:0 0 8px}section{border:1px solid #cfdcd8;border-radius:12px;padding:20px;margin:16px 0}a{color:#0F4C5C}li{margin:8px 0}ol{padding-left:22px}.b{display:inline-block;min-height:50px;padding:12px 22px;border:0;border-radius:8px;background:#E36414;color:#1A1D20;font:700 16px system-ui,sans-serif;text-decoration:none;cursor:pointer}.z{background:#fff;color:#0F4C5C;border:1px solid #80868b;margin-top:10px}.l{background:none;border:0;padding:14px 0;font:inherit;text-decoration:underline;cursor:pointer;color:#1A1D20}.g{background:#E2ECE9;color:#0F4C5C;border-radius:12px;padding:12px 16px}label{display:flex;gap:12px;padding:9px 0}input{width:22px;height:22px;accent-color:#0F4C5C}:focus-visible{outline:2px solid #0F4C5C;outline-offset:3px}</style></head><body><header><a href="' . esc_url( home_url( '/app-store/' ) ) . '">' . AVK_ABSENDER . '</a></header><main><h1>' . esc_html( $titel ) . '</h1>' . $inhalt . '</main></body></html>'; // phpcs:ignore -- Inhalt ist oben maskiert.
	exit;
}

/* ---------- Datenschutz-Werkzeuge von WordPress ---------- */

add_filter( 'wp_privacy_personal_data_exporters', function ( $l ) {
	$l['appvorkoster'] = array( 'exporter_friendly_name' => AVK_NAME, 'callback' => function ( $email ) {
		$t = avk_tester( strtolower( $email ), 'email' );
		if ( ! $t ) { return array( 'data' => array(), 'done' => true ); }
		$d = array();
		foreach ( array( 'email', 'name', 'einwilligung', 'angemeldet', 'bestaetigt' ) as $f ) { $d[] = array( 'name' => $f, 'value' => (string) $t->$f ); }
		foreach ( avk_teilnahmen( $t->id ) as $k => $x ) { $d[] = array( 'name' => 'Test ' . $k, 'value' => 'eingeladen: ' . $x->eingeladen . ', dabei: ' . $x->dabei ); }
		return array( 'data' => array( array( 'group_id' => 'appvorkoster', 'group_label' => AVK_NAME, 'item_id' => 'avk-' . $t->id, 'data' => $d ) ), 'done' => true );
	} );
	return $l;
} );
add_filter( 'wp_privacy_personal_data_erasers', function ( $l ) {
	$l['appvorkoster'] = array( 'eraser_friendly_name' => AVK_NAME, 'callback' => function ( $email ) {
		$t = avk_tester( strtolower( $email ), 'email' );
		if ( $t ) { avk_loeschen( $t->id ); }
		return array( 'items_removed' => (bool) $t, 'items_retained' => false, 'messages' => array(), 'done' => true );
	} );
	return $l;
} );

if ( is_admin() ) { require __DIR__ . '/verwaltung.php'; }
