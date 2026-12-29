package com.mahsuntv04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class MantikTest {
    @Test fun adresVeyaArama() {
        assertEquals("https://trtspor.com.tr", Adresler.adreseCevir(" trtspor.com.tr "))
        assertEquals("http://a.b/c?d=1", Adresler.adreseCevir("http://a.b/c?d=1"))
        assertEquals("https://192.168.1.5:8080/x", Adresler.adreseCevir("192.168.1.5:8080/x"))
        assertEquals("https://www.google.com/search?q=ma%C3%A7+%C3%B6zeti", Adresler.adreseCevir("maç özeti"))
        assertEquals("https://www.google.com/search?q=3.5+nedir", Adresler.adreseCevir("3.5 nedir"))
        assertNull(Adresler.adreseCevir("  "))
        assertNull(Adresler.adreseCevir("file:///etc/passwd"))
    }

    @Test fun alanAyiklama() {
        assertEquals("a.com", Adresler.alan("https://user@A.com:443/x"))
        assertEquals("site.com.tr", Adresler.kokAlan("video.site.com.tr"))
        assertEquals("site.co", Adresler.kokAlan("cdn.site.co"))
        assertTrue(Adresler.ayniSite("m.site.com.tr", "www.site.com.tr"))
        assertFalse(Adresler.ayniSite("a.com.tr", "b.com.tr"))
    }

    @Test fun reklamKurallari() {
        val r = ReklamEngelleyici()
        r.yukle("# not\na kotu.com\nt izci.net\np pop.org\n".reader().buffered())
        assertTrue(r.istekEngellensinMi("x.kotu.com", "site.com"))
        assertTrue(r.istekEngellensinMi("izci.net", "site.com"))
        assertFalse("yalnızca pencere kuralı", r.istekEngellensinMi("pop.org", "site.com"))
        assertTrue(r.pencereEngellensinMi("pop.org", "site.com"))
        assertFalse("kendi sitesi", r.istekEngellensinMi("cdn.kotu.com", "kotu.com"))
        assertFalse("benzer ad", r.istekEngellensinMi("cokkotu.com", "site.com"))
    }

    @Test fun gercekListe() {
        val r = ReklamEngelleyici()
        r.yukle(File("src/main/assets/reklam_alanlari.txt").bufferedReader())
        assertTrue(r.istekEngellensinMi("securepubads.g.doubleclick.net", "site.com"))
        assertTrue(r.pencereEngellensinMi("propellerads.com", "site.com") || r.pencereEngellensinMi("popads.net", "site.com"))
        for (iyi in listOf("www.google.com", "www.youtube.com", "trtspor.com.tr", "cdn.jsdelivr.net", "github.com"))
            assertFalse(iyi, r.pencereEngellensinMi(iyi, "site.com"))
    }

    @Test fun videoTanima() {
        assertEquals(Video.Tur.HLS, VideoYakalayici.urldenTur("https://a.com/canli/index.M3U8?token=x"))
        assertEquals(Video.Tur.MP4, VideoYakalayici.urldenTur("https://a.com/film.mp4#t=3"))
        assertEquals(Video.Tur.DASH, VideoYakalayici.urldenTur("https://a.com/m.mpd"))
        assertNull("yayın parçası", VideoYakalayici.urldenTur("https://a.com/v/seg-12.mp4"))
        assertNull(VideoYakalayici.urldenTur("https://a.com/v/12.ts"))
        assertNull(VideoYakalayici.urldenTur("https://a.com/ara?q=x.mp4"))
        assertNull(VideoYakalayici.urldenTur("blob:https://a.com/1"))
        assertEquals(Video.Tur.HLS, VideoYakalayici.mimedenTur("application/vnd.apple.mpegurl; charset=utf-8"))
        assertNull(VideoYakalayici.mimedenTur("video/MP2T"))
    }

    @Test fun yakalayiciTekrariAlmazVeCereziTasimaz() {
        var bildirim = 0
        val y = VideoYakalayici { bildirim++ }
        repeat(3) { y.ekle("https://a.com/1.m3u8", Video.Tur.HLS, mapOf("Referer" to "r", "Cookie" to "gizli"), "") }
        assertEquals(1, y.adet)
        assertEquals(1, bildirim)
        assertEquals(mapOf("Referer" to "r"), y.videolar[0].basliklar)
    }

    private fun gezdir(hz: Int, saniye: Float): ImlecFizigi {
        val f = ImlecFizigi(340f, 1640f)
        f.alan(1920f, 1080f); f.git(100f, 500f); f.yon(1, 0)
        repeat((hz * saniye).toInt()) { f.ilerlet(1f / hz) }
        return f
    }

    @Test fun imlecKareHizindanBagimsiz() {
        assertEquals(gezdir(60, 1f).x, gezdir(30, 1f).x, 25f)
    }

    @Test fun imlecSicramaz() {
        val f = ImlecFizigi(340f, 1640f)
        f.alan(1920f, 1080f); f.git(0f, 500f); f.yon(1, 0)
        var onceki = f.x
        var oncekiAdim = 0f
        repeat(60) {
            f.ilerlet(1f / 60)
            val adim = f.x - onceki
            assertTrue("geri gitti", adim > 0)
            assertTrue("adım sıçradı: $oncekiAdim -> $adim", abs(adim - oncekiAdim) < 2.5f)
            onceki = f.x; oncekiAdim = adim
        }
        f.yon(0, 0)
        var kare = 0
        while (f.hareketli) { f.ilerlet(1f / 60); kare++ }
        assertTrue("durması $kare kare sürdü", kare < 15)
    }

    @Test fun imlecEkrandaKalirVeKenardaKaydirir() {
        val f = gezdir(60, 3f)
        assertEquals(1919f, f.x, 0.01f)
        assertEquals(1, f.kenarX)
        f.yon(-1, 0)
        repeat(180) { f.ilerlet(1f / 60) }
        assertEquals(0f, f.x, 0.01f)
        assertEquals("sol kenar menüye ayrılmıştır", 0, f.kenarX)
    }
}
