package com.example.ridervoice.orders

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.ridervoice.voice.RiderLanguage
import java.util.Calendar
import java.util.Locale

fun formatCents(cents: Long): String = String.format(Locale.US, "$%d.%02d", cents / 100, cents % 100)

enum class OrderStatus { PENDING, ACCEPTED, REJECTED, EXPIRED }
enum class DeliveryStage { PICKUP, DROPOFF, DELIVERED }

internal enum class DeliveryApp(val label: String, val color: Int) {
    GRAB("Grab", 0xFF6DE8A4.toInt()),
    FOODPANDA("foodpanda", 0xFFFF96BE.toInt()),
    DELIVEROO("Deliveroo", 0xFF6DE1DD.toInt())
}

internal enum class TravelMode(val mapsValue: String) {
    BICYCLE("bicycling"),
    MOTORBIKE("two-wheeler")
}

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

data class Delivery(val order: Order, val stage: DeliveryStage) {
    val destination: String get() = if (stage == DeliveryStage.PICKUP) order.pickup else order.dropoff
}

data class OrderRecord(val order: Order, val status: OrderStatus, val stage: DeliveryStage?)
data class RiderSummary(val earnedToday: Long, val deliveredToday: Int)

class OrderDb(context: Context, databaseName: String = "orders.db") :
    SQLiteOpenHelper(context, databaseName, null, 2) {

    private val orderColumns = "id, platform, restaurant, pickup, dropoff, fee_cents, distance_m"

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE orders (id INTEGER PRIMARY KEY AUTOINCREMENT, platform TEXT, restaurant TEXT, " +
                "pickup TEXT, dropoff TEXT, fee_cents INTEGER, distance_m INTEGER, status TEXT, " +
                "delivery_stage TEXT, delivered_at INTEGER)"
        )
        installDeliveryIndex(db)
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion != 1 || newVersion != 2) error("Missing orders migration from $oldVersion to $newVersion")
        db.execSQL("ALTER TABLE orders ADD COLUMN delivery_stage TEXT")
        db.execSQL("ALTER TABLE orders ADD COLUMN delivered_at INTEGER")
        installDeliveryIndex(db)
    }

    private fun installDeliveryIndex(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE UNIQUE INDEX orders_one_active_delivery ON orders(status) " +
                "WHERE status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF')"
        )
    }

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

    private fun Cursor.order() = Order(
        getLong(0), getString(1), getString(2), getString(3), getString(4), getInt(5), getInt(6)
    )

    fun nextPending(): Order? =
        readableDatabase.rawQuery(
            "SELECT $orderColumns FROM orders WHERE status = 'PENDING' ORDER BY id LIMIT 1", null
        ).use { if (it.moveToFirst()) it.order() else null }

    fun pendingOrder(id: Long): Order? =
        readableDatabase.rawQuery(
            "SELECT $orderColumns FROM orders WHERE id = ? AND status = 'PENDING'", arrayOf(id.toString())
        ).use { if (it.moveToFirst()) it.order() else null }

    fun activeDelivery(): Delivery? =
        readableDatabase.rawQuery(
            "SELECT $orderColumns, delivery_stage FROM orders " +
                "WHERE status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF') LIMIT 1", null
        ).use { if (it.moveToFirst()) Delivery(it.order(), DeliveryStage.valueOf(it.getString(7))) else null }

    fun finish(id: Long, status: OrderStatus, platform: String? = null): Boolean {
        require(status != OrderStatus.PENDING)
        return writableDatabase.update(
            "orders", ContentValues().apply {
                put("status", status.name)
                if (platform != null) put("platform", platform)
            },
            "id = ? AND status = 'PENDING'", arrayOf(id.toString())
        ) == 1
    }

    fun acceptForDelivery(id: Long, platform: String? = null): Boolean =
        writableDatabase.update(
            "orders", ContentValues().apply {
                put("status", OrderStatus.ACCEPTED.name)
                put("delivery_stage", DeliveryStage.PICKUP.name)
                if (platform != null) put("platform", platform)
            },
            "id = ? AND status = 'PENDING' AND NOT EXISTS (" +
                "SELECT 1 FROM orders WHERE status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF'))",
            arrayOf(id.toString())
        ) == 1

    fun advance(delivery: Delivery): Boolean {
        val next = when (delivery.stage) {
            DeliveryStage.PICKUP -> DeliveryStage.DROPOFF
            DeliveryStage.DROPOFF -> DeliveryStage.DELIVERED
            DeliveryStage.DELIVERED -> return false
        }
        return writableDatabase.update(
            "orders", ContentValues().apply {
                put("delivery_stage", next.name)
                if (next == DeliveryStage.DELIVERED) put("delivered_at", System.currentTimeMillis())
            },
            "id = ? AND status = 'ACCEPTED' AND delivery_stage = ?",
            arrayOf(delivery.order.id.toString(), delivery.stage.name)
        ) == 1
    }

    fun summary(): RiderSummary {
        val midnight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis.toString()
        return readableDatabase.rawQuery(
            """
            SELECT COALESCE(SUM(CASE WHEN delivered_at >= ? THEN fee_cents END), 0),
                   COUNT(CASE WHEN delivered_at >= ? THEN 1 END)
            FROM orders
            """.trimIndent(), arrayOf(midnight, midnight)
        ).use { c ->
            c.moveToFirst()
            RiderSummary(c.getLong(0), c.getInt(1))
        }
    }

    fun orderHistory(): List<OrderRecord> =
        readableDatabase.rawQuery(
            """
            SELECT $orderColumns, status, delivery_stage FROM orders
            WHERE status IN ('ACCEPTED', 'REJECTED')
            ORDER BY CASE WHEN delivery_stage IN ('PICKUP', 'DROPOFF') THEN 0 ELSE 1 END, id DESC
            LIMIT 50
            """.trimIndent(), null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(OrderRecord(c.order(), OrderStatus.valueOf(c.getString(7)),
                        c.getString(8)?.let(DeliveryStage::valueOf)))
                }
            }
        }

    fun refillQueue(): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val busy = db.rawQuery(
                "SELECT 1 FROM orders WHERE status = 'PENDING' OR delivery_stage IN ('PICKUP', 'DROPOFF') LIMIT 1", null
            ).use { it.moveToFirst() }
            if (!busy) seed(db)
            db.setTransactionSuccessful()
            return !busy
        } finally {
            db.endTransaction()
        }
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
