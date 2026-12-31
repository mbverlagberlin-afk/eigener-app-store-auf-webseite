<?php
/**
 * Plugin Name: Rundumheld für Chromebook
 * Description: Stellt die Web-App „Rundumheld für Chromebook“ unter /rundumheld-chromebook/ bereit. Speichert nichts und ändert keine anderen Seiten.
 * Version: 1.2.0
 * Author: OneBerlinMedia
 */
if (!defined('ABSPATH')) { exit; }

add_action('init', function () {
    $pfad = wp_parse_url(isset($_SERVER['REQUEST_URI']) ? $_SERVER['REQUEST_URI'] : '', PHP_URL_PATH);
    if (is_string($pfad) && untrailingslashit($pfad) === '/rundumheld-chromebook') {
        wp_safe_redirect(plugins_url('app/index.html?v=1.2.0', __FILE__), 302);
        exit;
    }
}, 0);
