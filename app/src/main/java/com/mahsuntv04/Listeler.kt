package com.mahsuntv04

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class Satir(
    val baslik: String,
    val alt: String,
    val bilgi: String,
    val ac: () -> Unit,
    val sil: (() -> Unit)? = null,
)

/** Panellerdeki (geçmiş, son kullanılanlar, videolar) satır listesi */
class SatirAdaptoru : RecyclerView.Adapter<SatirAdaptoru.Tutucu>() {
    class Tutucu(v: View) : RecyclerView.ViewHolder(v) {
        val govde: View = v.findViewById(R.id.satirGovde)
        val baslik: TextView = v.findViewById(R.id.satirBaslik)
        val alt: TextView = v.findViewById(R.id.satirAlt)
        val bilgi: TextView = v.findViewById(R.id.satirBilgi)
        val sil: View = v.findViewById(R.id.satirSil)
    }

    private var satirlar: List<Satir> = emptyList()

    fun goster(yeni: List<Satir>) {
        satirlar = yeni
        notifyDataSetChanged()
    }

    override fun getItemCount() = satirlar.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Tutucu(LayoutInflater.from(parent.context).inflate(R.layout.satir_liste, parent, false))

    override fun onBindViewHolder(t: Tutucu, konum: Int) {
        val s = satirlar[konum]
        t.baslik.text = s.baslik
        t.alt.text = s.alt
        t.bilgi.text = s.bilgi
        t.govde.setOnClickListener { s.ac() }
        t.sil.visibility = if (s.sil != null) View.VISIBLE else View.GONE
        t.sil.setOnClickListener { s.sil?.invoke() }
    }
}

/** Ana sayfadaki "Son kullanılanlar" kutuları */
class SiteAdaptoru(private val ac: (String) -> Unit) : RecyclerView.Adapter<SiteAdaptoru.Tutucu>() {
    class Tutucu(v: View) : RecyclerView.ViewHolder(v) {
        val harf: TextView = v.findViewById(R.id.kutuHarf)
        val baslik: TextView = v.findViewById(R.id.kutuBaslik)
        val alan: TextView = v.findViewById(R.id.kutuAlan)
    }

    private var siteler: List<GecmisDeposu.Kayit> = emptyList()

    fun goster(yeni: List<GecmisDeposu.Kayit>) {
        siteler = yeni
        notifyDataSetChanged()
    }

    override fun getItemCount() = siteler.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Tutucu(LayoutInflater.from(parent.context).inflate(R.layout.kutu_site, parent, false))

    override fun onBindViewHolder(t: Tutucu, konum: Int) {
        val s = siteler[konum]
        t.harf.text = s.alan.take(1).uppercase()
        t.baslik.text = s.baslik
        t.alan.text = s.alan
        t.itemView.setOnClickListener { ac(s.url) }
    }
}
