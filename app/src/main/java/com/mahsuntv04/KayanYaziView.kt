package com.mahsuntv04

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import kotlin.math.abs
import kotlin.random.Random

/**
 * Açılış ve kapanış yazısı: parlayan, iz bırakan yazı ekranı sağdan sola geçer;
 * ortada yavaşlar, kenarlarda hızlanır.
 */
class KayanYaziView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs), Choreographer.FrameCallback {

    private class Isik(val y: Float, val boy: Float, val hiz: Float, val faz: Float, val saydamlik: Int)

    private val yazi = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-black", Typeface.ITALIC)
        letterSpacing = 0.04f
    }
    private val parlama = Paint(Paint.FILTER_BITMAP_FLAG)
    private val zemin = Paint()
    private val isikBoya = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val cizgi = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matris = Matrix()
    private val isiklar: List<Isik>

    private var metin = ""
    private var sure = 1f
    private var bitince: (() -> Unit)? = null
    private var sonKare = 0L
    private var gecen = 0f
    private var genislik = 0f
    private var parlamaResmi: Bitmap? = null
    private var parlamaBosluk = 0f
    private var degrade: LinearGradient? = null

    val oynuyor get() = bitince != null

    init {
        val r = Random(4)
        isiklar = List(26) {
            Isik(r.nextFloat(), 0.05f + r.nextFloat() * 0.18f, 0.5f + r.nextFloat() * 1.3f, r.nextFloat(), 30 + r.nextInt(90))
        }
    }

    fun oynat(metin: String, saniye: Float, bitince: () -> Unit) {
        this.metin = metin
        this.sure = saniye
        this.bitince = bitince
        gecen = 0f
        sonKare = 0L
        visibility = VISIBLE
        alpha = 1f
        if (width > 0) hazirla()
        Choreographer.getInstance().postFrameCallback(this)
    }

    /** Animasyonu hemen bitirir */
    fun atla() {
        val b = bitince ?: return
        bitince = null
        Choreographer.getInstance().removeFrameCallback(this)
        b()
    }

    override fun doFrame(zaman: Long) {
        if (bitince == null) return
        if (sonKare != 0L) gecen += ((zaman - sonKare) / 1e9f).coerceAtMost(0.05f)
        sonKare = zaman
        invalidate()
        if (gecen >= sure) atla() else Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        bitince = null
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w > 0 && h > 0 && metin.isNotEmpty()) hazirla()
    }

    private fun hazirla() {
        val w = width.toFloat()
        val h = height.toFloat()
        yazi.textSize = 100f
        yazi.textSize = minOf(100f * (w * 0.84f) / yazi.measureText(metin), h * 0.2f)
        genislik = yazi.measureText(metin)

        zemin.shader = RadialGradient(
            w / 2, h / 2, w * 0.65f, intArrayOf(0xFF16305C.toInt(), 0xFF0A1428.toInt(), 0xFF04070F.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        degrade = LinearGradient(
            0f, 0f, genislik * 0.5f, yazi.textSize * 0.4f,
            intArrayOf(0xFFFF7A1A.toInt(), 0xFFFFC23D.toInt(), Color.WHITE, 0xFF35E0FF.toInt(), 0xFFFF7A1A.toInt()),
            floatArrayOf(0f, 0.35f, 0.5f, 0.65f, 1f), Shader.TileMode.REPEAT,
        )
        cizgi.shader = LinearGradient(
            -w * 0.3f, 0f, w * 0.3f, 0f,
            intArrayOf(Color.TRANSPARENT, 0xFF35E0FF.toInt(), Color.TRANSPARENT), null, Shader.TileMode.CLAMP,
        )

        // Bulanık parlama pahalıdır: bir kez, küçük bir resme çizilir, sonra yalnızca kaydırılır
        parlamaBosluk = yazi.textSize * 0.5f
        val bw = ((genislik + 2 * parlamaBosluk) * PARLAMA_OLCEK).toInt().coerceAtLeast(1)
        val bh = ((yazi.textSize + 2 * parlamaBosluk) * PARLAMA_OLCEK).toInt().coerceAtLeast(1)
        val resim = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(resim)
        c.scale(PARLAMA_OLCEK, PARLAMA_OLCEK)
        val p = Paint(yazi).apply {
            shader = null
            color = 0xFFFF7A1A.toInt()
            maskFilter = BlurMaskFilter(yazi.textSize * 0.22f, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawText(metin, parlamaBosluk, parlamaBosluk + yazi.textSize * 0.82f, p)
        parlamaResmi = resim
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val d = degrade ?: return
        val t = (gecen / sure).coerceIn(0f, 1f)
        canvas.drawRect(0f, 0f, w, h, zemin)

        for (i in isiklar) {
            // Işık çizgileri yazıyla aynı yöne akar
            val ilerleme = (i.faz + gecen * i.hiz) % 1f
            val x = w * (1.3f - ilerleme * 1.6f)
            isikBoya.color = Color.argb(i.saydamlik, 120, 200, 255)
            isikBoya.strokeWidth = h * 0.0035f
            canvas.drawLine(x, i.y * h, x + i.boy * w, i.y * h, isikBoya)
        }

        val u = 2 * t - 1
        val konum = -(0.10f * u + 0.90f * u * u * u)
        val yolculuk = w / 2 + genislik / 2 + parlamaBosluk
        val sol = w / 2 + konum * yolculuk - genislik / 2
        val hiz = 0.10f + 2.70f * u * u
        val satir = h / 2 + yazi.textSize * 0.32f

        val ortada = (1 - abs(konum)).coerceIn(0f, 1f)
        cizgi.alpha = (ortada * 200).toInt()
        canvas.save()
        canvas.translate(w / 2, satir + yazi.textSize * 0.45f)
        canvas.drawRect(-w * 0.3f, 0f, w * 0.3f, h * 0.004f, cizgi)
        canvas.restore()

        parlamaResmi?.let {
            parlama.alpha = (150 + 105 * abs(((gecen * 1.4f) % 2f) - 1)).toInt()
            matris.setScale(1 / PARLAMA_OLCEK, 1 / PARLAMA_OLCEK)
            matris.postTranslate(sol - parlamaBosluk, satir - parlamaBosluk - yazi.textSize * 0.82f)
            canvas.drawBitmap(it, matris, parlama)
        }

        matris.setTranslate(sol - gecen * genislik * 0.35f, 0f)
        d.setLocalMatrix(matris)
        yazi.shader = d
        for (iz in 3 downTo 0) {
            yazi.alpha = when (iz) { 0 -> 255; 1 -> 90; 2 -> 45; else -> 20 }
            canvas.drawText(metin, sol + iz * hiz * genislik * 0.012f, satir, yazi)
        }
    }

    private companion object {
        const val PARLAMA_OLCEK = 0.25f
    }
}
