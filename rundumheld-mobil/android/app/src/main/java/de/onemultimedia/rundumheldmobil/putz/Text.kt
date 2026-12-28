package de.onemultimedia.rundumheldmobil.putz

import java.util.Locale

/** Setzt Werte in einen Text ein, Zahlen in deutscher Schreibweise. */
fun tr(text: String, vararg a: Any?): String = if (a.isEmpty()) text else String.format(Locale.GERMANY, text, *a)
