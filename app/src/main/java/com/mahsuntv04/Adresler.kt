package com.mahsuntv04

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/** Adres (URL) yardımcıları. Android'e bağımlı değildir, birim testleri vardır. */
object Adresler {
    private val SEMA = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")
    private val ALAN = Regex("^(localhost|[^\\s/:]+\\.[^\\s/:.]{2,}|\\d{1,3}(\\.\\d{1,3}){3})(:\\d+)?([/?#].*)?$")

    /** "com.tr", "co.uk" gibi iki parçalı uzantıların ilk parçası */
    private val IKINCI_DUZEY = setOf("com", "co", "net", "org", "gov", "edu", "gen", "web", "bel", "k12", "av", "dr", "ac")

    /** Yazılan metni açılacak adrese çevirir: adres ise adres, değilse Google araması. */
    fun adreseCevir(girdi: String): String? {
        val metin = girdi.trim()
        return when {
            metin.isEmpty() -> null
            SEMA.matches(metin) -> if (webMi(metin)) metin else null
            ALAN.matches(metin) -> "https://$metin"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(metin, "UTF-8")
        }
    }

    fun webMi(url: String?): Boolean =
        url != null && (url.startsWith("http://", true) || url.startsWith("https://", true))

    /** Alan adını küçük harfle döndürür; çözümlenemezse null */
    fun alan(url: String?): String? {
        if (url == null) return null
        val basla = url.indexOf("://").takeIf { it > 0 }?.plus(3) ?: return null
        var son = url.length
        for (i in basla until url.length) {
            val c = url[i]
            if (c == '/' || c == '?' || c == '#' || c == '\\') { son = i; break }
        }
        val yetki = url.substring(basla, son).substringAfterLast('@')
        val ad = if (yetki.startsWith("[")) yetki.substringBefore(']') + "]" else yetki.substringBefore(':')
        return ad.lowercase(Locale.ROOT).trimEnd('.').ifEmpty { null }
    }

    /** "video.site.com.tr" -> "site.com.tr" */
    fun kokAlan(alan: String): String {
        if (alan.startsWith("[") || alan.all { it.isDigit() || it == '.' }) return alan
        val p = alan.split('.')
        if (p.size <= 2) return alan
        val n = if (p.last().length == 2 && p[p.size - 2] in IKINCI_DUZEY) 3 else 2
        return p.takeLast(n).joinToString(".")
    }

    fun ayniSite(a: String?, b: String?): Boolean = a != null && b != null && kokAlan(a) == kokAlan(b)

    /** Göreli adresi sayfaya göre tam adrese çevirir */
    fun tamAdres(taban: String?, url: String): String? = when {
        webMi(url) -> url
        taban == null -> null
        else -> runCatching { URI(taban).resolve(url).toString() }.getOrNull()?.takeIf { webMi(it) }
    }
}
