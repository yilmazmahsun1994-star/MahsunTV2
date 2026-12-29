package com.mahsuntv04

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/** Uygulamayı 1080p Android TV ekranında açıp kumanda tuşlarıyla gezer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EkranTest {
    private lateinit var denetim: ActivityController<MainActivity>
    private val etkinlik get() = denetim.get()
    private val menu get() = etkinlik.findViewById<ViewGroup>(R.id.menu)
    private val imlec get() = etkinlik.findViewById<View>(R.id.imlec)
    private val yazi get() = etkinlik.findViewById<KayanYaziView>(R.id.kayanYazi)
    private val web get() = etkinlik.findViewById<ViewGroup>(R.id.webKutusu).getChildAt(0) as WebView

    @Before fun ac() {
        // Kareler gerçek ekrandaki gibi yaklaşık 60 Hz aralıkla gelsin
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        etkinligiOlustur()
        assertTrue("açılış yazısı oynuyor olmalı", yazi.oynuyor)
    }

    private fun etkinligiOlustur() {
        denetim = Robolectric.buildActivity(MainActivity::class.java).setup()
        bekle(100)
    }

    /** Saat kare kare ilerletilir; tek seferde ilerletilirse aradaki kareler atlanır */
    private fun bekle(ms: Long) {
        var kalan = ms
        while (kalan > 0) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(16, kalan)))
            kalan -= 16
        }
    }

    /** Arka plandaki veritabanı işlerinin sonucu ana iş parçacığına ulaşana dek bekler */
    private fun veriBekle(kosul: () -> Boolean) {
        val son = System.nanoTime() + 5_000_000_000
        while (!kosul() && System.nanoTime() < son) { Thread.sleep(10); bekle(20) }
        assertTrue("beklenen durum oluşmadı", kosul())
    }

    private fun yazilariGec() { bekle(5000); assertFalse(yazi.oynuyor) }

    private fun tus(kod: Int, ms: Long) {
        etkinlik.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, kod))
        bekle(ms)
        etkinlik.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, kod))
        bekle(300)
    }

    private fun tiklaMenu(on: String) {
        tus(KeyEvent.KEYCODE_MENU, 20)
        val hedef = (0 until menu.childCount).map { menu.getChildAt(it) as TextView }.first { it.text.startsWith(on) }
        hedef.performClick()
        bekle(100)
    }

    private fun resim(ad: String) {
        val kok = etkinlik.findViewById<View>(R.id.kok)
        val b = Bitmap.createBitmap(kok.width, kok.height, Bitmap.Config.ARGB_8888)
        kok.draw(Canvas(b))
        val klasor = File("build/ekranlar").apply { mkdirs() }
        File(klasor, "$ad-${android.os.Build.VERSION.SDK_INT}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun acilisYazisiKayarSonraAnaSayfaGelir() {
        assertEquals("MAHSUN TV SPORTS SUNAR", etkinlik.getString(R.string.acilis_yazisi))
        bekle(900); resim("acilis-1")
        bekle(1000); resim("acilis-2")
        bekle(1300); resim("acilis-3")
        yazilariGec()
        assertEquals(View.GONE, yazi.visibility)
        assertEquals(View.VISIBLE, etkinlik.findViewById<View>(R.id.anaSayfa).visibility)
        resim("ana-bos")
    }

    @Test fun tuslarSolKenardaBelirirImlecGidinceKaybolur() {
        yazilariGec()
        assertEquals(View.INVISIBLE, menu.visibility)
        assertEquals(960f, imlec.translationX, 1f)
        tus(KeyEvent.KEYCODE_DPAD_LEFT, 1500)
        assertEquals(0f, imlec.translationX, 0f)
        assertEquals(View.VISIBLE, menu.visibility)
        assertEquals(0f, menu.translationX, 0f)
        assertEquals("tuşlar solda", 0, menu.left)
        resim("menu")
        tus(KeyEvent.KEYCODE_DPAD_RIGHT, 900)
        assertTrue(imlec.translationX > menu.width)
        bekle(300)
        assertEquals(View.INVISIBLE, menu.visibility)
    }

    @Test fun kenaraDayaliImlecTusaTiklar() {
        yazilariGec()
        tus(KeyEvent.KEYCODE_DPAD_LEFT, 1500)
        assertEquals(0f, imlec.translationX, 0f)
        tus(KeyEvent.KEYCODE_DPAD_CENTER, 50) // ekranın ortası: "Son kullanılanlar"
        val panel = etkinlik.findViewById<View>(R.id.panel)
        veriBekle { panel.visibility == View.VISIBLE }
        assertEquals("Son kullanılanlar", etkinlik.findViewById<TextView>(R.id.panelBaslik).text)
    }

    @Test fun uzunBasincaTuslarAcilirTiklamaOlmaz() {
        yazilariGec()
        tus(KeyEvent.KEYCODE_DPAD_CENTER, 900)
        assertEquals(View.VISIBLE, menu.visibility)
        assertTrue(imlec.translationX < menu.width)
        assertEquals(View.GONE, etkinlik.findViewById<View>(R.id.panel).visibility)
    }

    @Test fun gecmisVeSonKullanilanlar() {
        yazilariGec()
        val depo = GecmisDeposu(etkinlik.applicationContext)
        depo.hepsiniSil()
        depo.ekle("https://www.trtspor.com.tr/futbol", 1_000)
        depo.baslikYaz("https://www.trtspor.com.tr/futbol", "Futbol Haberleri")
        depo.ekle("https://www.ntvspor.net/", 2_000)
        depo.ekle("https://www.trtspor.com.tr/basketbol", 3_000)
        depo.ekle("https://www.trtspor.com.tr/basketbol", 4_000)
        assertEquals("art arda aynı sayfa tek kayıt", 3, depo.gecmis().size)
        assertEquals(listOf("trtspor.com.tr", "ntvspor.net"), depo.sonKullanilanlar(10).map { it.alan })
        assertEquals("https://www.trtspor.com.tr/basketbol", depo.sonKullanilanlar(10)[0].url)

        tiklaMenu("Ana sayfa")
        val sonlar = etkinlik.findViewById<ViewGroup>(R.id.anaSonlar)
        veriBekle { bekle(50); sonlar.childCount == 2 }
        tiklaMenu("Geçmiş")
        val liste = etkinlik.findViewById<ViewGroup>(R.id.panelListe)
        veriBekle { bekle(50); liste.childCount == 3 }
        bekle(300); resim("gecmis")
        liste.getChildAt(1).findViewById<View>(R.id.satirSil).performClick()
        veriBekle { bekle(50); liste.childCount == 2 }
        tus(KeyEvent.KEYCODE_BACK, 20) // açık kalan sol tuşlar
        tus(KeyEvent.KEYCODE_BACK, 20)
        assertEquals(View.GONE, etkinlik.findViewById<View>(R.id.panel).visibility)
        resim("ana-dolu")
        sonlar.getChildAt(0).performClick()
        assertEquals("https://www.trtspor.com.tr/basketbol", shadowOf(web).lastLoadedUrl)
    }

    @Test fun kapatTusuYaziylaKapatir() {
        yazilariGec()
        assertEquals("MAHSUN TV SPORTS GÜLE GÜLE", etkinlik.getString(R.string.kapanis_yazisi))
        tiklaMenu("Kapat")
        assertTrue(yazi.oynuyor)
        assertFalse("yazı bitmeden kapanmamalı", etkinlik.isFinishing)
        bekle(1500); resim("kapanis")
        bekle(2500)
        assertTrue(etkinlik.isFinishing)
        denetim.pause().stop().destroy()
    }

    @Test fun acilisTamamTusuylaAtlanir() {
        tus(KeyEvent.KEYCODE_DPAD_CENTER, 20)
        assertFalse(yazi.oynuyor)
        assertNotEquals(true, etkinlik.isFinishing)
    }

    @Test fun oynaticiAcilir() {
        val v = Video("https://ornek.com/a.m3u8", Video.Tur.HLS, mapOf("Referer" to "https://ornek.com/", "User-Agent" to "UA"), "Maç")
        val o = Robolectric.buildActivity(OynaticiActivity::class.java, OynaticiActivity.niyet(etkinlik, v)).setup()
        assertFalse(o.get().isFinishing)
        o.pause().stop().destroy()
    }
}
