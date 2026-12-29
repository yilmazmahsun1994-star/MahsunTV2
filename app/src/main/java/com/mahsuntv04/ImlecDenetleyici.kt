package com.mahsuntv04

import android.os.SystemClock
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration

/**
 * Kumandanın yön tuşlarıyla gezen imleç.
 *
 * Her ekran yenilemesinde (60 Hz) Choreographer ile bir adım ilerler. İmleç ayrı bir donanım
 * katmanıdır ve yalnızca yeri değiştirilir; altındaki sayfa yeniden çizilmez.
 * Tıklama, üzerine gelme ve kaydırma olayları [hedef] görünümüne gerçek bir işaretçiden
 * geliyormuş gibi gönderilir. (Yaklaşım için TV Bro'nun imleci örnek alındı.)
 */
class ImlecDenetleyici(
    private val imlec: View,
    private val hedef: View,
    private val dinleyici: Dinleyici,
) : Choreographer.FrameCallback {

    interface Dinleyici {
        fun imlecTasindi(x: Float, y: Float)
        fun uzunBasildi()
        /** İmleç hareketsizken gizlenebilir mi? */
        fun gizlenebilirMi(): Boolean
    }

    private val yogunluk = imlec.resources.displayMetrics.density
    private val fizik = ImlecFizigi(EN_AZ_HIZ * yogunluk, EN_COK_HIZ * yogunluk)
    private val saat = Choreographer.getInstance()
    private val basiliTuslar = HashSet<Int>()
    private var calisiyor = false
    private var sonKare = 0L
    private var sonUzerine = 0L
    private var uzunBasmaOldu = false
    private var okBasili = false
    private var ilkYerlesim = true

    val x get() = fizik.x
    val y get() = fizik.y

    private val gizle = Runnable {
        if (dinleyici.gizlenebilirMi()) imlec.animate().alpha(0f).setDuration(250).start() else gizlemeyiPlanla()
    }
    private val uzunBasma = Runnable {
        uzunBasmaOldu = true
        dinleyici.uzunBasildi()
    }

    init {
        imlec.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        hedef.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val w = (r - l).toFloat()
            val h = (b - t).toFloat()
            fizik.alan(w, h)
            if (ilkYerlesim && w > 0 && h > 0) {
                ilkYerlesim = false
                fizik.git(w / 2, h / 2)
            }
            yerlestir()
        }
    }

    /** Tuş imlece aitse true */
    fun tus(olay: KeyEvent): Boolean {
        val asagi = olay.action == KeyEvent.ACTION_DOWN
        when (olay.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_UP_LEFT, KeyEvent.KEYCODE_DPAD_UP_RIGHT,
            KeyEvent.KEYCODE_DPAD_DOWN_LEFT, KeyEvent.KEYCODE_DPAD_DOWN_RIGHT -> {
                if (asagi) basiliTuslar.add(olay.keyCode) else basiliTuslar.remove(olay.keyCode)
                yonuGuncelle()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> okTusu(olay, asagi)
            else -> return false
        }
        return true
    }

    private fun okTusu(olay: KeyEvent, asagi: Boolean) {
        if (asagi) {
            if (olay.repeatCount > 0 || okBasili) return
            okBasili = true
            uzunBasmaOldu = false
            goster()
            imlec.animate().scaleX(0.8f).scaleY(0.8f).setDuration(60).start()
            imlec.postDelayed(uzunBasma, ViewConfiguration.getLongPressTimeout() + 150L)
        } else if (okBasili) {
            okBasili = false
            imlec.removeCallbacks(uzunBasma)
            imlec.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
            if (!uzunBasmaOldu && !olay.isCanceled) tikla()
        }
    }

    private fun yonuGuncelle() {
        fun basili(vararg k: Int) = if (k.any { it in basiliTuslar }) 1 else 0
        val sol = basili(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP_LEFT, KeyEvent.KEYCODE_DPAD_DOWN_LEFT)
        val sag = basili(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN_RIGHT)
        val ust = basili(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP_LEFT, KeyEvent.KEYCODE_DPAD_UP_RIGHT)
        val alt = basili(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN_LEFT, KeyEvent.KEYCODE_DPAD_DOWN_RIGHT)
        fizik.yon(sag - sol, alt - ust)
        if (fizik.hareketli) baslat()
    }

    private fun baslat() {
        goster()
        if (calisiyor) return
        calisiyor = true
        sonKare = 0L
        saat.postFrameCallback(this)
    }

    override fun doFrame(zaman: Long) {
        if (!calisiyor) return
        // İlk karede ve uzun takılmalarda imleç sıçramasın
        val dt = if (sonKare == 0L) 1f / 60 else ((zaman - sonKare) / 1e9f).coerceIn(0f, 0.05f)
        sonKare = zaman
        fizik.ilerlet(dt)
        yerlestir()
        dinleyici.imlecTasindi(fizik.x, fizik.y)

        val simdi = SystemClock.uptimeMillis()
        if (fizik.kenarX != 0 || fizik.kenarY != 0) {
            tekerlek(fizik.kenarX * dt, -fizik.kenarY * dt)
        } else if (simdi - sonUzerine >= UZERINE_ARALIGI) {
            sonUzerine = simdi
            isaretci(MotionEvent.ACTION_HOVER_MOVE)
        }

        if (fizik.hareketli) {
            saat.postFrameCallback(this)
        } else {
            calisiyor = false
            isaretci(MotionEvent.ACTION_HOVER_MOVE)
            gizlemeyiPlanla()
        }
    }

    private fun yerlestir() {
        imlec.translationX = fizik.x
        imlec.translationY = fizik.y
    }

    fun goster() {
        imlec.removeCallbacks(gizle)
        imlec.visibility = View.VISIBLE
        if (imlec.alpha < 1f) {
            imlec.animate().cancel()
            imlec.alpha = 1f
        }
        gizlemeyiPlanla()
    }

    /** Gerçek bir fare kullanılıyorsa sanal imleç çekilir */
    fun sakla() {
        birak()
        imlec.removeCallbacks(gizle)
        imlec.visibility = View.INVISIBLE
    }

    fun git(px: Float, py: Float) {
        fizik.git(px, py)
        yerlestir()
        goster()
        dinleyici.imlecTasindi(fizik.x, fizik.y)
        // Menü yerine kayınca altındaki tuş vurgulansın
        imlec.postDelayed({ isaretci(MotionEvent.ACTION_HOVER_MOVE) }, 200)
    }

    /** Pencere odağı gidince tuş bırakma olayı gelmez; imleç takılı kalmasın */
    fun birak() {
        basiliTuslar.clear()
        fizik.dur()
        calisiyor = false
        saat.removeFrameCallback(this)
        okBasili = false
        imlec.removeCallbacks(uzunBasma)
        imlec.animate().cancel()
        imlec.scaleX = 1f
        imlec.scaleY = 1f
    }

    private fun gizlemeyiPlanla() {
        imlec.removeCallbacks(gizle)
        imlec.postDelayed(gizle, GIZLENME_SURESI)
    }

    private fun tikla() {
        val basla = SystemClock.uptimeMillis()
        val tx = fizik.x
        val ty = fizik.y
        dokun(basla, basla, MotionEvent.ACTION_DOWN, tx, ty)
        imlec.postDelayed({ dokun(basla, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, tx, ty) }, 40)
    }

    private fun dokun(basla: Long, simdi: Long, eylem: Int, tx: Float, ty: Float) {
        val e = MotionEvent.obtain(basla, simdi, eylem, tx, ty, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        hedef.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun isaretci(eylem: Int, yatay: Float = 0f, dikey: Float = 0f) {
        val simdi = SystemClock.uptimeMillis()
        val ozellik = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE }
        val konum = MotionEvent.PointerCoords().apply {
            // Kenardaki imleç de sayfanın içinde bir noktayı göstersin
            x = fizik.x.coerceIn(1f, maxOf(1f, hedef.width - 2f))
            y = fizik.y.coerceIn(1f, maxOf(1f, hedef.height - 2f))
            setAxisValue(MotionEvent.AXIS_HSCROLL, yatay)
            setAxisValue(MotionEvent.AXIS_VSCROLL, dikey)
        }
        val e = MotionEvent.obtain(
            simdi, simdi, eylem, 1, arrayOf(ozellik), arrayOf(konum), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0,
        )
        hedef.dispatchGenericMotionEvent(e)
        e.recycle()
    }

    /** Fare tekerleği gibi kaydırır; sayfa içindeki kaydırılabilir kutularda da çalışır */
    private fun tekerlek(yatay: Float, dikey: Float) {
        val adet = KAYDIRMA_HIZI / TEKERLEK_ADIMI
        isaretci(MotionEvent.ACTION_SCROLL, yatay * adet, dikey * adet)
    }

    private companion object {
        // dp/saniye
        const val EN_AZ_HIZ = 170f
        const val EN_COK_HIZ = 820f
        const val KAYDIRMA_HIZI = 900f
        /** Sistemin bir tekerlek tıkı için kullandığı kaydırma (dp) */
        const val TEKERLEK_ADIMI = 64f
        const val UZERINE_ARALIGI = 50L
        const val GIZLENME_SURESI = 4000L
    }
}
