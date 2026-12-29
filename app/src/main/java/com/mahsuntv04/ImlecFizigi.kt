package com.mahsuntv04

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/**
 * İmlecin hareket hesabı. Konum, kare sayısına göre değil geçen süreye göre ilerler;
 * böylece kare hızı ne olursa olsun imleç aynı hızda ve ondalıklı (alt piksel) konumla kayar.
 * Hız, hedef hıza üstel olarak yaklaşır: kalkış ve duruş yumuşaktır.
 */
class ImlecFizigi(private val enAzHiz: Float, private val enCokHiz: Float) {
    var x = 0f; private set
    var y = 0f; private set
    private var hizX = 0f
    private var hizY = 0f
    private var basiliSure = 0f
    private var genislik = 0f
    private var yukseklik = 0f

    /** Yön: her bileşen -1, 0 veya 1 */
    var yonX = 0; private set
    var yonY = 0; private set

    val hareketli get() = yonX != 0 || yonY != 0 || abs(hizX) > DURMA_ESIGI || abs(hizY) > DURMA_ESIGI

    fun alan(w: Float, h: Float) {
        genislik = w; yukseklik = h
        git(x, y)
    }

    fun git(px: Float, py: Float) {
        x = px.coerceIn(0f, maxOf(0f, genislik - 1))
        y = py.coerceIn(0f, maxOf(0f, yukseklik - 1))
    }

    fun yon(dx: Int, dy: Int) {
        if (yonX == 0 && yonY == 0 && (dx != 0 || dy != 0)) basiliSure = 0f
        yonX = dx; yonY = dy
    }

    fun dur() {
        yonX = 0; yonY = 0; hizX = 0f; hizY = 0f
    }

    /** Bir kare ilerletir; [dt] saniye */
    fun ilerlet(dt: Float) {
        basiliSure += dt
        val s = (basiliSure / HIZLANMA_SURESI).coerceIn(0f, 1f)
        val hiz = enAzHiz + (enCokHiz - enAzHiz) * s * s * (3 - 2 * s)
        val boy = hypot(yonX.toFloat(), yonY.toFloat()).coerceAtLeast(1f)
        hizX = yaklas(hizX, yonX / boy * hiz, dt)
        hizY = yaklas(hizY, yonY / boy * hiz, dt)
        val eskiX = x + hizX * dt
        val eskiY = y + hizY * dt
        git(eskiX, eskiY)
        if (x != eskiX) hizX = 0f
        if (y != eskiY) hizY = 0f
    }

    private fun yaklas(v: Float, hedef: Float, dt: Float): Float =
        hedef + (v - hedef) * exp(-dt / if (hedef == 0f) DURMA_SABITI else KALKIS_SABITI)

    /** İmleç alt/üst/sağ kenardayken hâlâ o yöne itiliyorsa sayfa kaydırılır. */
    val kenarX get() = if (yonX > 0 && x >= genislik - 1) 1 else 0
    val kenarY get() = when {
        yonY > 0 && y >= yukseklik - 1 -> 1
        yonY < 0 && y <= 0f -> -1
        else -> 0
    }

    private companion object {
        const val HIZLANMA_SURESI = 0.9f
        const val KALKIS_SABITI = 0.05f
        const val DURMA_SABITI = 0.03f
        const val DURMA_ESIGI = 6f
    }
}
