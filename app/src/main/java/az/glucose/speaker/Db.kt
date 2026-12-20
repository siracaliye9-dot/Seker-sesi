package az.glucose.speaker

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Telefonda saxlanan gündəlik: sensordan gələn ölçülər (readings) və
 * əl ilə / səslə yazılan qeydlər (entries: şəkər, insulin, yemək).
 * Şəkər həmişə mmol/L-də saxlanır.
 */
class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "gundelik.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE readings(ts INTEGER NOT NULL, mmol REAL NOT NULL, synced INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX readings_ts ON readings(ts)")
        db.execSQL(
            "CREATE TABLE entries(id TEXT PRIMARY KEY, ts INTEGER NOT NULL, mmol REAL, rapid REAL, " +
                "long REAL, carbs REAL, food TEXT, note TEXT, raw TEXT)"
        )
        db.execSQL("CREATE INDEX entries_ts ON entries(ts)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE readings ADD COLUMN synced INTEGER NOT NULL DEFAULT 0")
    }

    /** Hələ ortaq yaddaşa göndərilməmiş ölçülər (ən köhnədən). */
    @Synchronized
    fun unsynced(limit: Int): List<Pair<Long, Double>> {
        val out = ArrayList<Pair<Long, Double>>()
        readableDatabase.rawQuery(
            "SELECT ts, mmol FROM readings WHERE synced=0 ORDER BY ts LIMIT $limit", null
        ).use { c -> while (c.moveToNext()) out.add(c.getLong(0) to c.getDouble(1)) }
        return out
    }

    @Synchronized
    fun markSynced(ts: Long) {
        writableDatabase.execSQL("UPDATE readings SET synced=1 WHERE ts=?", arrayOf<Any>(ts))
    }

    /** Sensor ölçüsünü yazır. SiBionics bildirişi tez-tez təkrarlanır: 4 dəqiqədən tez gələni keçirik. */
    @Synchronized
    fun addSensor(mmol: Double, ts: Long = System.currentTimeMillis()): Boolean {
        val db = writableDatabase
        db.rawQuery("SELECT ts FROM readings ORDER BY ts DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst() && ts - c.getLong(0) < 4 * 60_000L) return false
        }
        db.insert("readings", null, ContentValues().apply { put("ts", ts); put("mmol", mmol) })
        return true
    }

    @Synchronized
    fun saveEntry(o: JSONObject) {
        val v = ContentValues().apply {
            put("id", o.getString("id"))
            put("ts", o.getLong("ts"))
            for (k in listOf("mmol", "rapid", "long", "carbs")) {
                if (o.isNull(k) || !o.has(k)) putNull(k) else put(k, o.getDouble(k))
            }
            for (k in listOf("food", "note", "raw")) put(k, o.optString(k, ""))
        }
        writableDatabase.insertWithOnConflict("entries", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun deleteEntry(id: String) {
        writableDatabase.delete("entries", "id=?", arrayOf(id))
    }

    @Synchronized
    fun deleteReading(ts: Long) {
        writableDatabase.delete("readings", "ts=?", arrayOf(ts.toString()))
    }

    /** Son [days] günün məlumatı JSON kimi: {readings:[[ts,mmol],...], entries:[{...}]} */
    @Synchronized
    fun dump(days: Int): JSONObject {
        val from = System.currentTimeMillis() - days * 86_400_000L
        val db = readableDatabase
        val r = JSONArray()
        db.rawQuery("SELECT ts, mmol FROM readings WHERE ts>=? ORDER BY ts", arrayOf(from.toString())).use { c ->
            while (c.moveToNext()) r.put(JSONArray().put(c.getLong(0)).put(c.getDouble(1)))
        }
        val e = JSONArray()
        db.rawQuery(
            "SELECT id, ts, mmol, rapid, long, carbs, food, note, raw FROM entries WHERE ts>=? ORDER BY ts",
            arrayOf(from.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject().put("id", c.getString(0)).put("ts", c.getLong(1))
                for ((i, k) in listOf(2 to "mmol", 3 to "rapid", 4 to "long", 5 to "carbs")) {
                    o.put(k, if (c.isNull(i)) JSONObject.NULL else c.getDouble(i))
                }
                o.put("food", c.getString(6) ?: "").put("note", c.getString(7) ?: "").put("raw", c.getString(8) ?: "")
                e.put(o)
            }
        }
        return JSONObject().put("readings", r).put("entries", e)
    }

    companion object {
        @Volatile
        private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) {
            inst ?: Db(ctx.applicationContext).also { inst = it }
        }
    }
}
