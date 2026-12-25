<?php
defined( 'ABSPATH' ) || exit;

function avk_zahlen( $app ) {
	global $wpdb;
	return $wpdb->get_row( $wpdb->prepare( 'SELECT COUNT(*) alle, SUM(CASE WHEN p.exportiert IS NULL THEN 1 ELSE 0 END) neu, SUM(CASE WHEN p.exportiert IS NOT NULL AND p.eingeladen IS NULL THEN 1 ELSE 0 END) bereit, COUNT(p.eingeladen) eingeladen, COUNT(p.dabei) dabei, SUM(CASE WHEN p.dabei <= %s THEN 1 ELSE 0 END) voll FROM ' . avk_t( 'teilnahme' ) . ' p JOIN ' . avk_t( 'tester' ) . ' t ON t.id = p.tester WHERE t.bestaetigt IS NOT NULL AND p.app = %s', gmdate( 'Y-m-d H:i:s', time() - AVK_TAGE * DAY_IN_SECONDS ), $app ) );
}
function avk_url( $mehr = array() ) { return add_query_arg( array( 'page' => 'appvorkoster' ) + $mehr, admin_url( 'admin.php' ) ); }

add_action( 'admin_menu', function () {
	global $wpdb;
	$neu = (int) $wpdb->get_var( 'SELECT COUNT(DISTINCT p.tester) FROM ' . avk_t( 'teilnahme' ) . ' p JOIN ' . avk_t( 'tester' ) . ' t ON t.id = p.tester WHERE t.bestaetigt IS NOT NULL AND p.exportiert IS NULL' );
	add_menu_page( AVK_NAME, AVK_NAME . ( $neu ? ' <span class="awaiting-mod">' . $neu . '</span>' : '' ), 'manage_options', 'appvorkoster', 'avk_uebersicht', 'dashicons-smartphone', 58 );
} );

foreach ( array( 'liste', 'einladen', 'apps', 'loeschen' ) as $avk_a ) {
	add_action( 'admin_post_avk_' . $avk_a, function () use ( $avk_a ) {
		if ( ! current_user_can( 'manage_options' ) ) { wp_die( 'Keine Berechtigung.', 403 ); }
		check_admin_referer( 'avk_' . $avk_a );
		call_user_func( 'avk_tun_' . $avk_a );
	} );
}
function avk_zurueck( $text, $art = 'success' ) {
	set_transient( 'avk_meldung_' . get_current_user_id(), array( $text, $art ), 60 );
	wp_safe_redirect( avk_url() );
	exit;
}
function avk_gewaehlt() {
	$k = sanitize_key( $_POST['app'] ?? '' );
	if ( ! isset( avk_apps()[ $k ] ) ) { avk_zurueck( 'Diese App gibt es nicht.', 'error' ); }
	return $k;
}

/** Immer die ganze Liste, denn ein CSV-Upload ersetzt in der Play Console die bisherige. */
function avk_tun_liste() {
	global $wpdb;
	$k = avk_gewaehlt();
	$z = $wpdb->get_results( $wpdb->prepare( 'SELECT p.id, t.email FROM ' . avk_t( 'teilnahme' ) . ' p JOIN ' . avk_t( 'tester' ) . ' t ON t.id = p.tester WHERE t.bestaetigt IS NOT NULL AND p.app = %s ORDER BY t.email', $k ) );
	if ( ! $z ) { avk_zurueck( 'Für diese App gibt es noch keine bestätigten Tester.', 'warning' ); }
	foreach ( $z as $x ) { $wpdb->query( $wpdb->prepare( 'UPDATE ' . avk_t( 'teilnahme' ) . ' SET exportiert = %s WHERE id = %d AND exportiert IS NULL', avk_jetzt(), $x->id ) ); }
	nocache_headers();
	header( 'Content-Type: text/csv; charset=UTF-8' );
	header( 'Content-Disposition: attachment; filename="tester-' . $k . '-' . gmdate( 'Y-m-d' ) . '.csv"' );
	echo implode( "\n", wp_list_pluck( $z, 'email' ) ) . "\n"; // phpcs:ignore -- Textdatei mit geprüften Adressen
	exit;
}

function avk_tun_einladen() {
	global $wpdb;
	$k = avk_gewaehlt();
	$a = avk_apps()[ $k ];
	if ( empty( $a['live'] ) ) { avk_zurueck( 'Setze zuerst unten bei der App das Häkchen „Test läuft bei Google“.', 'error' ); }
	if ( empty( $_POST['hochgeladen'] ) ) { avk_zurueck( 'Bitte bestätige zuerst, dass die Liste in der Play Console gespeichert ist.', 'error' ); }
	$z = $wpdb->get_results( $wpdb->prepare( 'SELECT p.id pid, t.* FROM ' . avk_t( 'teilnahme' ) . ' p JOIN ' . avk_t( 'tester' ) . ' t ON t.id = p.tester WHERE t.bestaetigt IS NOT NULL AND p.app = %s AND p.exportiert IS NOT NULL AND p.eingeladen IS NULL ORDER BY p.id LIMIT %d', $k, AVK_JE_KLICK ) );
	$gut = $schlecht = 0;
	foreach ( $z as $t ) {
		// Erst belegen, dann senden: Ein Doppelklick verschickt so nichts zweimal.
		if ( ! $wpdb->query( $wpdb->prepare( 'UPDATE ' . avk_t( 'teilnahme' ) . ' SET eingeladen = %s WHERE id = %d AND eingeladen IS NULL', avk_jetzt(), $t->pid ) ) ) { continue; }
		$ok = avk_mail( $t, $a['name'] . ': Dein Test kann losgehen', array(
			'du bist für den Test von <b>' . esc_html( $a['name'] ) . '</b> im Google Play Store freigeschaltet. So geht es:',
			'<b>1.</b> Öffne auf deinem Handy die <a href="' . esc_url( avk_testlink( $a ) ) . '">Testseite bei Google</a> und stimme zu, Tester zu werden. Melde dich dort mit <b>' . esc_html( $t->email ) . '</b> an.<br><b>2.</b> Installiere die App über den Link auf der Testseite.<br><b>3.</b> Bleib bitte mindestens ' . AVK_TAGE . ' Tage dabei und benutze die App ab und zu.',
			'Hast du die App schon von unserer Webseite? Dann kann Google die Installation ablehnen. In dem Fall musst du die alte App vorher entfernen. Sichere vorher, was du behalten willst.',
			'Drück danach kurz auf den Knopf, damit wir wissen, dass es geklappt hat.',
		), 'Ich bin dabei', avk_link( $t ) );
		if ( $ok ) { $gut++; } else { $schlecht++; $wpdb->update( avk_t( 'teilnahme' ), array( 'eingeladen' => null ), array( 'id' => $t->pid ) ); }
	}
	$rest = (int) avk_zahlen( $k )->bereit;
	avk_zurueck( "Verschickte Einladungen für {$a['name']}: $gut." . ( $schlecht ? " Nicht verschickt: $schlecht." : '' ) . ( $rest ? " Es warten noch $rest. Klicke dafür noch einmal." : '' ), $schlecht ? 'warning' : 'success' );
}

function avk_tun_apps() {
	$neu = array();
	foreach ( (array) ( $_POST['a'] ?? array() ) as $k => $x ) {
		$name  = sanitize_text_field( wp_unslash( $x['name'] ?? '' ) );
		$paket = trim( sanitize_text_field( wp_unslash( $x['paket'] ?? '' ) ) );
		if ( '' === $name && '' === $paket ) { continue; }
		if ( '' === $name || ! preg_match( '/^[a-zA-Z]\w*(\.[a-zA-Z]\w*)+$/', $paket ) ) { avk_zurueck( 'Nicht gespeichert: Jede App braucht einen Namen und einen Paketnamen wie de.firma.app.', 'error' ); }
		$k = 'neu' === $k ? substr( sanitize_key( remove_accents( $name ) ), 0, 40 ) : sanitize_key( $k );
		if ( '' === $k || isset( $neu[ $k ] ) ) { avk_zurueck( 'Nicht gespeichert: Diese App gibt es schon.', 'error' ); }
		$neu[ $k ] = array( 'name' => $name, 'paket' => $paket, 'text' => sanitize_text_field( wp_unslash( $x['text'] ?? '' ) ), 'sucht' => empty( $x['sucht'] ) ? 0 : 1, 'live' => empty( $x['live'] ) ? 0 : 1 );
	}
	update_option( 'avk_apps', $neu + avk_apps(), false );
	avk_zurueck( 'Apps gespeichert.' );
}
function avk_tun_loeschen() { avk_loeschen( (int) ( $_POST['id'] ?? 0 ) ); avk_zurueck( 'Tester gelöscht. Lade die Liste neu in die Play Console hoch, damit er auch dort verschwindet.' ); }

function avk_formular( $tun, $felder = '' ) { return '<form method="post" action="' . esc_url( admin_url( 'admin-post.php' ) ) . '" style="display:inline"><input type="hidden" name="action" value="avk_' . $tun . '">' . wp_nonce_field( 'avk_' . $tun, '_wpnonce', true, false ) . $felder; }

function avk_uebersicht() {
	global $wpdb;
	$m = get_transient( 'avk_meldung_' . get_current_user_id() );
	delete_transient( 'avk_meldung_' . get_current_user_id() );
	echo '<div class="wrap"><h1>' . AVK_NAME . '</h1><style>.avk-g{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,330px),1fr));gap:16px;margin:16px 0}.avk-k{background:#fff;border:1px solid #c3c4c7;border-radius:8px;padding:16px}.avk-k h2{margin:0 0 8px}.avk-k progress{width:100%;height:12px;accent-color:#d3091c}.avk-k .s{margin:14px 0 0}.avk-k .button{margin-top:6px}.avk-r{overflow-x:auto}</style>';
	if ( $m ) { echo '<div class="notice notice-' . esc_attr( $m[1] ) . '"><p>' . esc_html( $m[0] ) . '</p></div>'; }
	echo '<p>Google verlangt bei neueren privaten Entwicklerkonten vor der Veröffentlichung mindestens ' . AVK_TESTER . ' Tester, die ' . AVK_TAGE . ' Tage am Stück dabei sind. Plane lieber 20 ein, falls jemand abspringt.</p><div class="avk-g">';
	foreach ( avk_apps() as $k => $a ) {
		$z = avk_zahlen( $k );
		$f = '<input type="hidden" name="app" value="' . esc_attr( $k ) . '">';
		echo '<div class="avk-k"><h2>' . esc_html( $a['name'] ) . '</h2><progress max="' . AVK_TESTER . '" value="' . min( AVK_TESTER, (int) $z->alle ) . '" aria-label="Tester"></progress><p><b>' . (int) $z->alle . ' von ' . AVK_TESTER . ' Testern</b> angemeldet<br>' . (int) $z->eingeladen . ' eingeladen, ' . (int) $z->dabei . ' haben den Beitritt gemeldet, ' . (int) $z->voll . ' davon seit ' . AVK_TAGE . ' Tagen</p>';
		echo '<div class="s"><b>1. Liste in die Play Console</b><br>' . ( $z->neu ? 'Neu, noch nicht in der Liste: <b>' . (int) $z->neu . '</b>' : 'Keine neuen Tester.' ) . '<br>' . avk_formular( 'liste', $f ) . '<button class="button"' . disabled( ! $z->alle, true, false ) . '>CSV herunterladen</button></form><p class="description">Play Console: App → Testen → Geschlossener Test → Track verwalten → Tester → E-Mail-Liste → CSV hochladen, speichern.</p></div>';
		echo '<div class="s"><b>2. Einladungen verschicken</b><br>' . (int) $z->bereit . ' warten auf ihre Einladung.<br>';
		if ( empty( $a['live'] ) ) { echo '<em>Erst möglich, wenn unten „Test läuft bei Google“ angehakt ist.</em>'; }
		else { echo avk_formular( 'einladen', $f ) . '<label><input type="checkbox" name="hochgeladen" value="1" required> Die Liste ist in der Play Console gespeichert</label><br><button class="button button-primary"' . disabled( ! $z->bereit, true, false ) . '>Einladungen senden</button></form>'; }
		echo '</div></div>';
	}
	echo '</div><h2>Apps</h2>' . avk_formular( 'apps' ) . '<div class="avk-r"><table class="widefat striped"><thead><tr><th>Name</th><th>Paketname</th><th>Kurztext</th><th>Sucht Tester</th><th>Test läuft bei Google</th></tr></thead><tbody>';
	foreach ( avk_apps() + array( 'neu' => array( 'name' => '', 'paket' => '', 'text' => '', 'sucht' => 1, 'live' => 0 ) ) as $k => $a ) {
		$n = 'a[' . esc_attr( $k ) . ']';
		echo '<tr><td><input name="' . $n . '[name]" value="' . esc_attr( $a['name'] ) . '" placeholder="Neue App" aria-label="Name"></td><td><input name="' . $n . '[paket]" value="' . esc_attr( $a['paket'] ) . '" size="28" aria-label="Paketname"></td><td><input name="' . $n . '[text]" value="' . esc_attr( $a['text'] ) . '" size="28" aria-label="Kurztext"></td><td><input type="checkbox" name="' . $n . '[sucht]" value="1" aria-label="Sucht Tester"' . checked( ! empty( $a['sucht'] ), true, false ) . '></td><td><input type="checkbox" name="' . $n . '[live]" value="1" aria-label="Test läuft bei Google"' . checked( ! empty( $a['live'] ), true, false ) . '></td></tr>';
	}
	echo '</tbody></table></div><p><button class="button button-primary">Apps speichern</button></p></form>';
	$s = max( 1, (int) ( $_GET['s'] ?? 1 ) );
	$n = (int) $wpdb->get_var( 'SELECT COUNT(*) FROM ' . avk_t( 'tester' ) );
	echo '<h2>Tester (' . $n . ')</h2><div class="avk-r"><table class="widefat striped"><thead><tr><th>E-Mail</th><th>Name</th><th>Angemeldet</th><th>Bestätigt</th><th>Tests</th><th></th></tr></thead><tbody>';
	foreach ( $wpdb->get_results( $wpdb->prepare( 'SELECT * FROM ' . avk_t( 'tester' ) . ' ORDER BY id DESC LIMIT 50 OFFSET %d', ( $s - 1 ) * 50 ) ) as $t ) {
		$l = array();
		foreach ( avk_teilnahmen( $t->id ) as $k => $x ) { $l[] = esc_html( ( avk_apps()[ $k ]['name'] ?? $k ) . ': ' . ( $x->dabei ? 'dabei seit ' . avk_datum( $x->dabei ) : ( $x->eingeladen ? 'eingeladen ' . avk_datum( $x->eingeladen ) : 'wartet' ) ) ); }
		echo '<tr><td>' . esc_html( $t->email ) . '</td><td>' . esc_html( $t->name ) . '</td><td>' . esc_html( avk_datum( $t->angemeldet ) ) . '</td><td>' . esc_html( avk_datum( $t->bestaetigt ) ) . '</td><td>' . implode( '<br>', $l ) . '</td><td>' . avk_formular( 'loeschen', '<input type="hidden" name="id" value="' . (int) $t->id . '">' ) . '<button class="button-link-delete" onclick="return confirm(\'Diesen Tester löschen?\')">Löschen</button></form></td></tr>';
	}
	if ( ! $n ) { echo '<tr><td colspan="6">Noch keine Anmeldungen.</td></tr>'; }
	echo '</tbody></table></div>';
	if ( $n > 50 ) { echo '<p>' . paginate_links( array( 'base' => avk_url( array( 's' => '%#%' ) ), 'format' => '', 'current' => $s, 'total' => ceil( $n / 50 ) ) ) . '</p>'; }
	echo '</div>';
}
