package com.mahsuntv04

import java.util.Locale

/** Yakalanan bir video akışı ve onu oynatmak için gereken başlıklar */
data class Video(
    val url: String,
    val tur: Tur,
    val basliklar: Map<String, String>,
    val sayfaBasligi: String,
) {
    enum class Tur(val etiket: String, val mime: String) {
        HLS("HLS (m3u8)", "application/x-mpegURL"),
        DASH("DASH (mpd)", "application/dash+xml"),
        MP4("MP4", "video/mp4"),
        WEBM("WebM", "video/webm"),
        MKV("MKV", "video/x-matroska"),
        DIGER("Video", "video/*"),
    }

    /** Tek dosya olan videolar indirilebilir; HLS/DASH parçalı yayındır. */
    val indirilebilir get() = tur != Tur.HLS && tur != Tur.DASH
}

/** Sayfanın ağ isteklerinden video adreslerini ayıklayıp saklar. */
class VideoYakalayici(private val degisti: () -> Unit) {
    private val liste = LinkedHashMap<String, Video>()

    val videolar: List<Video> get() = synchronized(liste) { liste.values.toList() }
    val adet: Int get() = synchronized(liste) { liste.size }

    fun ekle(url: String, tur: Video.Tur, basliklar: Map<String, String>, sayfaBasligi: String) {
        val yeni = synchronized(liste) {
            if (url in liste || liste.size >= EN_COK) return
            liste[url] = Video(url, tur, basliklar.filterKeys { b -> TASINAN.any { it.equals(b, true) } }, sayfaBasligi)
            true
        }
        if (yeni) degisti()
    }

    fun temizle() {
        synchronized(liste) { liste.clear() }
        degisti()
    }

    companion object {
        private const val EN_COK = 40
        private val TASINAN = listOf("User-Agent", "Referer", "Origin")
        private val PARCA = Regex("(^|[/_.-])(seg|segment|frag|fragment|chunk|init|part)[_.-]?\\d*[^/]*\\.mp4$")

        /** Adresin uzantısından video türünü bulur; video değilse veya yayın parçasıysa null */
        fun urldenTur(url: String): Video.Tur? {
            if (!Adresler.webMi(url)) return null
            val yol = url.substringBefore('#').substringBefore('?').lowercase(Locale.ROOT)
            val dosya = yol.substringAfter("://").substringAfter('/', "")
            return when {
                dosya.endsWith(".m3u8") -> Video.Tur.HLS
                dosya.endsWith(".mpd") -> Video.Tur.DASH
                dosya.endsWith(".mp4") || dosya.endsWith(".m4v") -> if (PARCA.containsMatchIn(dosya)) null else Video.Tur.MP4
                dosya.endsWith(".webm") -> Video.Tur.WEBM
                dosya.endsWith(".mkv") -> Video.Tur.MKV
                else -> null
            }
        }

        /** Sunucunun bildirdiği içerik türünden video türünü bulur */
        fun mimedenTur(mime: String?): Video.Tur? {
            val m = mime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) ?: return null
            return when {
                m == "application/vnd.apple.mpegurl" || m == "application/x-mpegurl" ||
                    m == "audio/mpegurl" || m == "audio/x-mpegurl" -> Video.Tur.HLS
                m == "application/dash+xml" -> Video.Tur.DASH
                m == "video/mp4" -> Video.Tur.MP4
                m == "video/webm" -> Video.Tur.WEBM
                m == "video/x-matroska" -> Video.Tur.MKV
                m == "video/mp2t" || m == "video/iso.segment" -> null
                m.startsWith("video/") -> Video.Tur.DIGER
                else -> null
            }
        }
    }
}
