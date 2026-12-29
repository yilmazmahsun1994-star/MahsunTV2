package com.mahsuntv04

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Ziyaret edilen sayfalar. "Son kullanılanlar" aynı tablodan, site başına tek kayıtla üretilir. */
class GecmisDeposu(context: Context) : SQLiteOpenHelper(context, "gecmis.db", null, 1) {
    data class Kayit(val id: Long, val url: String, val baslik: String, val alan: String, val zaman: Long)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE gecmis(id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, " +
                "baslik TEXT NOT NULL, alan TEXT NOT NULL, zaman INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX gecmis_zaman ON gecmis(zaman)")
        db.execSQL("CREATE INDEX gecmis_alan ON gecmis(alan, zaman)")
    }

    override fun onUpgrade(db: SQLiteDatabase, eski: Int, yeni: Int) = Unit

    @Synchronized
    fun ekle(url: String, zaman: Long = System.currentTimeMillis()) {
        val alan = Adresler.alan(url)?.removePrefix("www.") ?: return
        val son = sorgu("SELECT * FROM gecmis ORDER BY id DESC LIMIT 1").firstOrNull()
        val degerler = ContentValues().apply {
            put("zaman", zaman)
        }
        if (son?.url == url) {
            writableDatabase.update("gecmis", degerler, "id=?", arrayOf(son.id.toString()))
            return
        }
        degerler.put("url", url)
        degerler.put("baslik", alan)
        degerler.put("alan", alan)
        writableDatabase.insert("gecmis", null, degerler)
        writableDatabase.execSQL("DELETE FROM gecmis WHERE id <= (SELECT MAX(id) FROM gecmis) - $EN_COK")
    }

    @Synchronized
    fun baslikYaz(url: String, baslik: String) {
        if (baslik.isBlank()) return
        val d = ContentValues().apply { put("baslik", baslik.trim()) }
        writableDatabase.update("gecmis", d, "url=?", arrayOf(url))
    }

    @Synchronized
    fun gecmis(adet: Int = 500): List<Kayit> = sorgu("SELECT * FROM gecmis ORDER BY zaman DESC, id DESC LIMIT $adet")

    /** Site başına en son açılan sayfa */
    @Synchronized
    fun sonKullanilanlar(adet: Int): List<Kayit> = sorgu(
        "SELECT * FROM gecmis WHERE id IN (SELECT MAX(id) FROM gecmis GROUP BY alan) ORDER BY zaman DESC, id DESC LIMIT $adet",
    )

    @Synchronized
    fun sil(id: Long) { writableDatabase.delete("gecmis", "id=?", arrayOf(id.toString())) }

    @Synchronized
    fun siteyiSil(alan: String) { writableDatabase.delete("gecmis", "alan=?", arrayOf(alan)) }

    @Synchronized
    fun hepsiniSil() { writableDatabase.delete("gecmis", null, null) }

    private fun sorgu(sql: String): List<Kayit> = readableDatabase.rawQuery(sql, null).use { c: Cursor ->
        List(c.count) {
            c.moveToPosition(it)
            Kayit(
                c.getLong(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("url")),
                c.getString(c.getColumnIndexOrThrow("baslik")),
                c.getString(c.getColumnIndexOrThrow("alan")),
                c.getLong(c.getColumnIndexOrThrow("zaman")),
            )
        }
    }

    private companion object {
        const val EN_COK = 2000
    }
}
