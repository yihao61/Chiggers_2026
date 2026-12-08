package com.example.ridervoice.orders

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.ridervoice.ai.Language
import java.util.Locale

// JOB: the demo orders and the database.

/** The delivery app the rider works for. Orders are shown and read out under its name. */
enum class DeliveryApp(val label: String, val color: Int) {
    GRAB("Grab", 0xFF00B14F.toInt()),
    FOODPANDA("foodpanda", 0xFFD70F64.toInt()),
    DELIVEROO("Deliveroo", 0xFF00CCBC.toInt())
}

data class Order(
    val id: Long,
    val platform: String,
    val restaurant: String,
    val pickup: String,
    val dropoff: String,
    val feeCents: Int,
    val distanceM: Int
) {
    val fee: String get() = String.format(Locale.US, "$%d.%02d", feeCents / 100, feeCents % 100)
    val km: String get() = String.format(Locale.US, "%.1f km", distanceM / 1000.0)

    private fun kmValue() = String.format(Locale.US, "%.1f", distanceM / 1000.0)

    /** The order read aloud in the chosen language. Kept short: less talking, less distraction. */
    fun spoken(language: Language): String {
        val p = language.phrases
        val money = p.dollars(feeCents / 100, feeCents % 100)
        return p.orderSpoken(platform, money, p.distance(kmValue()), p.route(pickup, dropoff))
    }

    /** The on-screen order block in the chosen language. */
    fun details(language: Language): String {
        val p = language.phrases
        return p.orderDetails(platform, restaurant, p.route(pickup, dropoff), p.distance(kmValue()))
    }
}

class OrderDb(context: Context) : SQLiteOpenHelper(context, "orders.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE orders (id INTEGER PRIMARY KEY AUTOINCREMENT, platform TEXT, restaurant TEXT, " +
                "pickup TEXT, dropoff TEXT, fee_cents INTEGER, distance_m INTEGER, status TEXT)"
        )
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS orders")
        onCreate(db)
    }

    /** Your demo orders. Edit these, then tap "Reset demo" in the app. */
    private fun seed(db: SQLiteDatabase) {
        add(db, "Green", "Ah Hock Chicken Rice", "Bedok", "Tampines", 720, 3200)
        add(db, "Pink", "Mama Prata Corner", "Punggol", "Sengkang", 540, 2100)
        add(db, "Green", "Wok This Way", "Toa Payoh", "Bishan", 600, 2800)
        add(db, "Pink", "Bubble Tea Lab", "Clementi", "Tuas", 980, 14500)
        add(db, "Green", "Satay Station", "Hougang", "Serangoon", 650, 3000)
    }

    private fun add(
        db: SQLiteDatabase, platform: String, restaurant: String,
        pickup: String, dropoff: String, feeCents: Int, distanceM: Int
    ) {
        db.insertOrThrow("orders", null, ContentValues().apply {
            put("platform", platform)
            put("restaurant", restaurant)
            put("pickup", pickup)
            put("dropoff", dropoff)
            put("fee_cents", feeCents)
            put("distance_m", distanceM)
            put("status", "PENDING")
        })
    }

    fun nextPending(): Order? =
        readableDatabase.rawQuery(
            "SELECT id, platform, restaurant, pickup, dropoff, fee_cents, distance_m " +
                "FROM orders WHERE status = 'PENDING' ORDER BY id LIMIT 1", null
        ).use { c ->
            if (!c.moveToFirst()) null
            else Order(
                c.getLong(0), c.getString(1), c.getString(2),
                c.getString(3), c.getString(4), c.getInt(5), c.getInt(6)
            )
        }

    fun setStatus(id: Long, status: String) {
        writableDatabase.update(
            "orders", ContentValues().apply { put("status", status) }, "id = ?", arrayOf(id.toString())
        )
    }

    fun count(status: String): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM orders WHERE status = ?", arrayOf(status)).use { c ->
            c.moveToFirst()
            c.getInt(0)
        }

    fun reset() {
        writableDatabase.delete("orders", null, null)
        seed(writableDatabase)
    }
}
