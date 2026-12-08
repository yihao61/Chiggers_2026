package com.example.ridervoice.orders

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.ridervoice.voice.RiderLanguage
import java.util.Locale

fun formatCents(cents: Long): String = String.format(Locale.US, "$%d.%02d", cents / 100, cents % 100)

enum class OrderStatus { PENDING, ACCEPTED, REJECTED, EXPIRED }

data class OrderTotals(
    val accepted: Int,
    val rejected: Int,
    val expired: Int,
    val pending: Int,
    val earnedCents: Long
)

data class Order(
    val id: Long,
    val platform: String,
    val restaurant: String,
    val pickup: String,
    val dropoff: String,
    val feeCents: Int,
    val distanceM: Int
) {
    val fee: String get() = formatCents(feeCents.toLong())
    val km: String get() = String.format(Locale.US, "%.1f km", distanceM / 1000.0)

    fun spoken(language: RiderLanguage): String = language.announce(platform, feeCents, distanceM, pickup, dropoff)
}

class OrderDb(context: Context, databaseName: String = "orders.db") :
    SQLiteOpenHelper(context, databaseName, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE orders (id INTEGER PRIMARY KEY AUTOINCREMENT, platform TEXT, restaurant TEXT, " +
                "pickup TEXT, dropoff TEXT, fee_cents INTEGER, distance_m INTEGER, status TEXT)"
        )
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Missing orders database migration from $oldVersion to $newVersion")
    }

    /** Existing installations keep their orders until the rider explicitly resets the demo. */
    private fun seed(db: SQLiteDatabase) {
        add(db, "Green", "Ah Hock Chicken Rice", "Bedok", "Tampines", 720, 3200)
        add(db, "Pink", "Mama Prata Corner", "Punggol", "Sengkang", 540, 2100)
        add(db, "Green", "Wok This Way", "Toa Payoh", "Bishan", 600, 2800)
        add(db, "Pink", "Bubble Tea Lab", "Clementi", "Tuas", 980, 14500)
        add(db, "Green", "Satay Station", "Hougang", "Serangoon", 650, 3000)
        add(db, "Pink", "Joo Chiat Noodle Bar", "Joo Chiat", "Marine Parade", 425, 1200)
        add(db, "Green", "Northpoint Bento", "Yishun", "Sembawang", 815, 3700)
        add(db, "Pink", "Holland Village Bakery", "Holland Village", "Bukit Timah", 1045, 5200)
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
            put("status", OrderStatus.PENDING.name)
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

    fun finish(id: Long, status: OrderStatus): Boolean {
        require(status != OrderStatus.PENDING)
        return writableDatabase.update(
            "orders", ContentValues().apply { put("status", status.name) },
            "id = ? AND status = 'PENDING'", arrayOf(id.toString())
        ) == 1
    }

    fun totals(): OrderTotals = readableDatabase.rawQuery(
        """
        SELECT COUNT(CASE WHEN status = 'ACCEPTED' THEN 1 END),
               COUNT(CASE WHEN status = 'REJECTED' THEN 1 END),
               COUNT(CASE WHEN status = 'EXPIRED' THEN 1 END),
               COUNT(CASE WHEN status = 'PENDING' THEN 1 END),
               COALESCE(SUM(CASE WHEN status = 'ACCEPTED' THEN fee_cents END), 0)
        FROM orders
        """.trimIndent(), null
    ).use { c ->
        c.moveToFirst()
        OrderTotals(c.getInt(0), c.getInt(1), c.getInt(2), c.getInt(3), c.getLong(4))
    }

    fun reset() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("orders", null, null)
            seed(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
