package com.mahsuntv04

import java.io.BufferedReader
import java.util.concurrent.atomic.AtomicInteger

/**
 * Alan adı tabanlı reklam ve açılır pencere engelleyici.
 * Kurallar EasyList'ten üretilir (bkz. tools/reklam_listesi_guncelle.py).
 * Sorgular WebView'in ağ iş parçacığından gelir; listeler yüklendikten sonra değişmez.
 */
class ReklamEngelleyici {
    private class Kurallar(val hepsi: Set<String>, val ucuncuTaraf: Set<String>, val pencere: Set<String>)

    @Volatile private var kurallar = Kurallar(emptySet(), emptySet(), emptySet())

    /** Engellenen reklam isteği ve pencere sayısı (uygulama açıldığından beri) */
    val sayac = AtomicInteger()

    fun yukle(okuyucu: BufferedReader) {
        val a = HashSet<String>(1 shl 17)
        val t = HashSet<String>()
        val p = HashSet<String>()
        okuyucu.forEachLine { satir ->
            if (satir.length > 2 && satir[1] == ' ') {
                val alan = satir.substring(2)
                when (satir[0]) {
                    'a' -> a.add(alan)
                    't' -> t.add(alan)
                    'p' -> p.add(alan)
                }
            }
        }
        kurallar = Kurallar(a, t, p)
    }

    /** Sayfanın içindeki bir istek (betik, resim, çerçeve...) reklam mı? */
    fun istekEngellensinMi(istekAlani: String?, sayfaAlani: String?): Boolean {
        if (istekAlani == null) return false
        val k = kurallar
        if (Adresler.ayniSite(istekAlani, sayfaAlani)) return false
        return icinde(k.hepsi, istekAlani) || icinde(k.ucuncuTaraf, istekAlani)
    }

    /** Açılır pencerenin veya sayfa yönlendirmesinin hedefi reklam mı? */
    fun pencereEngellensinMi(hedefAlani: String?, sayfaAlani: String?): Boolean {
        if (hedefAlani == null) return false
        val k = kurallar
        if (Adresler.ayniSite(hedefAlani, sayfaAlani)) return false
        return icinde(k.hepsi, hedefAlani) || icinde(k.pencere, hedefAlani) || icinde(k.ucuncuTaraf, hedefAlani)
    }

    /** Alanın kendisi ya da üst alanlarından biri kümede mi? (a.b.com -> b.com) */
    private fun icinde(kume: Set<String>, alan: String): Boolean {
        var d = alan
        while (true) {
            if (d in kume) return true
            val nokta = d.indexOf('.')
            if (nokta < 0) return false
            d = d.substring(nokta + 1)
        }
    }
}
