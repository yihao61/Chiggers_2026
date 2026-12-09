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

enum class OrderStatus { PENDING, ACCEPTED, REJECTED, EXPIRED, CANCELLED }
enum class DeliveryStage { PICKUP, DROPOFF, DELIVERED }

internal enum class DeliveryApp(val label: String, val color: Int) {
    GRAB("Grab", 0xFF6DE8A4.toInt()),
    FOODPANDA("Foodpanda", 0xFFFF96BE.toInt()),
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
    val distanceM: Int,
    val deliverByMillis: Long? = null,
    val readyAtMillis: Long? = null,
    val pickupByMillis: Long? = null
) {
    val fee: String get() = formatCents(feeCents.toLong())
    val km: String get() = String.format(Locale.US, "%.1f km", distanceM / 1000.0)

    fun spoken(language: RiderLanguage): String = language.announce(platform, feeCents, distanceM, pickup, dropoff)
}

data class Delivery(val order: Order, val stage: DeliveryStage, val pickedUpAt: Long? = null) {
    val destination: String get() = if (stage == DeliveryStage.PICKUP) order.pickup else order.dropoff
}

data class OrderRecord(val order: Order, val status: OrderStatus, val stage: DeliveryStage?)
data class EarningsDay(val date: String, val cents: Long, val deliveries: Int)

data class RiderSummary(val earnedToday: Long, val deliveredToday: Int)

/** Deliveries completed in one calendar month. [month] is "YYYY-MM"; [label] is "Mon YYYY". */
data class MonthlyStat(val month: String, val label: String, val deliveries: Int, val earnedCents: Long)

/**
 * Rider statistics for the stats page. Times are in milliseconds; a null delivery time means no
 * delivery has been timed yet (deliveries completed before timing was recorded are excluded).
 */
data class RiderStats(
    val avgDeliveryMsToday: Long?,
    val avgDeliveryMsAllTime: Long?,
    val fastestDeliveryMs: Long?,
    val earnedTodayCents: Long,
    val earnedAllTimeCents: Long,
    val deliveredToday: Int,
    val deliveredAllTime: Int,
    val acceptedAllTime: Int,
    val rejectedAllTime: Int,
    val expiredAllTime: Int,
    val months: List<MonthlyStat>
) {
    /** Share of decided offers that were accepted, 0..1, or null when nothing has been decided. */
    val acceptanceRate: Double?
        get() {
            val decided = acceptedAllTime + rejectedAllTime + expiredAllTime
            return if (decided == 0) null else acceptedAllTime.toDouble() / decided
        }
}

class OrderDb(context: Context, databaseName: String = "orders.db") :
    SQLiteOpenHelper(context, databaseName, null, 5) {

    private val orderColumns = "id, platform, restaurant, pickup, dropoff, fee_cents, distance_m, deliver_by"

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE orders (id INTEGER PRIMARY KEY AUTOINCREMENT, platform TEXT, restaurant TEXT, " +
                "pickup TEXT, dropoff TEXT, fee_cents INTEGER, distance_m INTEGER, status TEXT, " +
                "delivery_stage TEXT, delivered_at INTEGER, deliver_by INTEGER, picked_up_at INTEGER)"
        )
        installDeliveryIndex(db)
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        var version = oldVersion
        if (version == 1) {
            db.execSQL("ALTER TABLE orders ADD COLUMN delivery_stage TEXT")
            db.execSQL("ALTER TABLE orders ADD COLUMN delivered_at INTEGER")
            db.execSQL(
                "CREATE UNIQUE INDEX orders_one_active_delivery ON orders(status) " +
                    "WHERE status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF')"
            )
            version = 2
        }
        if (version == 2) {
            // Allow one active delivery per platform instead of one overall.
            db.execSQL("DROP INDEX IF EXISTS orders_one_active_delivery")
            installDeliveryIndex(db)
            version = 3
        }
        if (version == 3) {
            db.execSQL("ALTER TABLE orders ADD COLUMN deliver_by INTEGER")
            version = 4
        }
        if (version == 4) {
            // Record when each order is picked up, so delivery time (pickup -> delivered) is known.
            db.execSQL("ALTER TABLE orders ADD COLUMN picked_up_at INTEGER")
            version = 5
        }
        if (version != newVersion) error("Missing orders migration from $oldVersion to $newVersion")
    }

    private fun installDeliveryIndex(db: SQLiteDatabase) {
        // One active (not yet delivered) order per platform at a time.
        db.execSQL(
            "CREATE UNIQUE INDEX orders_one_active_delivery_per_platform ON orders(platform) " +
                "WHERE status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF')"
        )
    }

    private fun seed(db: SQLiteDatabase) {
        add(db, "Grab", "Ah Hock Chicken Rice", "Bedok", "Tampines", 720, 3200)
        add(db, "Foodpanda", "Mama Prata Corner", "Punggol", "Sengkang", 540, 2100)
        add(db, "Grab", "Wok This Way", "Toa Payoh", "Bishan", 600, 2800)
        add(db, "Foodpanda", "Bubble Tea Lab", "Clementi", "Tuas", 980, 14500)
        add(db, "Grab", "Satay Station", "Hougang", "Serangoon", 650, 3000)
        add(db, "Foodpanda", "Joo Chiat Noodle Bar", "Joo Chiat", "Marine Parade", 425, 1200)
        add(db, "Grab", "Northpoint Bento", "Yishun", "Sembawang", 815, 3700)
        add(db, "Foodpanda", "Holland Village Bakery", "Holland Village", "Bukit Timah", 1045, 5200)
        add(db, "Grab", "Tiong Bahru Roast Pork", "Tiong Bahru", "Outram", 480, 1500)
        add(db, "Foodpanda", "Geylang Lor 9 Beef Kway Teow", "Geylang", "Kallang", 560, 2400)
        add(db, "Deliveroo", "Changi Nasi Lemak", "Changi", "Pasir Ris", 690, 4100)
        add(db, "Foodpanda", "Jurong Point Dumplings", "Jurong West", "Boon Lay", 735, 3300)
        add(db, "Grab", "Katong Laksa House", "Katong", "Eunos", 505, 1800)
        add(db, "Foodpanda", "Ang Mo Kio Fishball Noodles", "Ang Mo Kio", "Yio Chu Kang", 440, 1600)
        add(db, "Deliveroo", "Woodlands Mala Pot", "Woodlands", "Admiralty", 870, 3900)
        add(db, "Foodpanda", "Chinatown Dim Sum", "Chinatown", "Tanjong Pagar", 620, 2200)
        add(db, "Grab", "Little India Briyani", "Little India", "Rochor", 575, 1900)
        add(db, "Deliveroo", "Orchard Sushi Express", "Orchard", "Somerset", 1120, 2600)
        add(db, "Grab", "Bukit Batok Prawn Mee", "Bukit Batok", "Bukit Gombak", 460, 1700)
        add(db, "Foodpanda", "Sengkang Korean BBQ", "Sengkang", "Buangkok", 940, 3100)
        add(db, "Deliveroo", "Pasir Ris Seafood", "Pasir Ris", "Tampines", 1280, 5600)
        add(db, "Foodpanda", "Marina Bay Poke Bowl", "Marina Bay", "Raffles Place", 985, 2300)
        add(db, "Grab", "Novena Cafe Brunch", "Novena", "Newton", 760, 2700)
        add(db, "Deliveroo", "Clementi Western Grill", "Clementi", "Dover", 690, 2000)
        add(db, "Grab", "Simei Vegetarian", "Simei", "Tampines", 410, 2500)
        add(db, "Deliveroo", "Harbourfront Teppanyaki", "Harbourfront", "Telok Blangah", 1340, 3400)
        add(db, "Grab", "Queenstown Chicken Chop", "Queenstown", "Commonwealth", 530, 1800)
        add(db, "Foodpanda", "Kovan Fried Hokkien Mee", "Kovan", "Hougang", 480, 2100)
        add(db, "Deliveroo", "Lavender Thai Boat Noodles", "Lavender", "Bugis", 595, 1600)
        add(db, "Foodpanda", "Boon Keng Economic Rice", "Boon Keng", "Farrer Park", 390, 1400)
        add(db, "Deliveroo", "Sembawang Hotpot", "Sembawang", "Yishun", 910, 3600)
        add(db, "Foodpanda", "Tampines Mala Xiang Guo", "Tampines", "Simei", 820, 2900)
        add(db, "Deliveroo", "Dhoby Ghaut Ramen Bar", "Dhoby Ghaut", "City Hall", 1050, 1500)
        add(db, "Foodpanda", "Paya Lebar Burger Joint", "Paya Lebar", "Aljunied", 715, 2300)
        add(db, "Deliveroo", "Bukit Panjang Roti Prata", "Bukit Panjang", "Choa Chu Kang", 455, 3800)
        add(db, "Foodpanda", "Serangoon Banana Leaf", "Serangoon", "Kovan", 640, 2000)
        add(db, "Grab", "Marsiling Fish Soup", "Marsiling", "Woodlands", 500, 2600)
        add(db, "Deliveroo", "Redhill Char Kway Teow", "Redhill", "Tiong Bahru", 470, 1900)
        add(db, "Grab", "Expo Bak Kut Teh", "Expo", "Changi", 680, 4300)
        add(db, "Foodpanda", "Botanic Gardens Salad Co", "Botanic Gardens", "Holland Village", 890, 2200)
        add(db, "Deliveroo", "MacPherson Zi Char", "MacPherson", "Ubi", 560, 1700)
        add(db, "Foodpanda", "Telok Ayer Taco Stand", "Telok Ayer", "Tanjong Pagar", 775, 1300)
        add(db, "Grab", "Jalan Besar Kaya Toast", "Jalan Besar", "Lavender", 360, 1500)
        add(db, "Deliveroo", "Bishan Donburi House", "Bishan", "Ang Mo Kio", 845, 2800)
        add(db, "Grab", "Tuas Trucker Canteen", "Tuas", "Jurong West", 1420, 12800)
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
        getLong(0), getString(1), getString(2), getString(3), getString(4), getInt(5), getInt(6), if (isNull(7)) null else getLong(7)
    )

    /** A random pending order, so offers don't always arrive in the same order. */
    fun nextPending(): Order? =
        readableDatabase.rawQuery(
            "SELECT $orderColumns FROM orders WHERE status = 'PENDING' ORDER BY RANDOM() LIMIT 1", null
        ).use { if (it.moveToFirst()) it.order() else null }

    /**
     * Up to [limit] random pending orders. The caller assigns each order a platform and picks the
     * first whose platform has no active delivery, so a busy platform is skipped without the
     * database needing to know how platforms are assigned.
     */
    fun somePending(limit: Int): List<Order> =
        readableDatabase.rawQuery(
            "SELECT $orderColumns FROM orders WHERE status = 'PENDING' ORDER BY RANDOM() LIMIT $limit", null
        ).use { c -> buildList { while (c.moveToNext()) add(c.order()) } }

    fun pendingOrder(id: Long): Order? =
        readableDatabase.rawQuery(
            "SELECT $orderColumns FROM orders WHERE id = ? AND status = 'PENDING'", arrayOf(id.toString())
        ).use { if (it.moveToFirst()) it.order() else null }

    /** The oldest in-progress delivery, or null. Prefer [activeDeliveries] for the full list. */
    fun activeDelivery(): Delivery? = activeDeliveries().firstOrNull()

    /** Every in-progress delivery, at most one per platform, oldest first. */
    fun activeDeliveries(): List<Delivery> =
        readableDatabase.rawQuery(
            "SELECT $orderColumns, delivery_stage, picked_up_at FROM orders " +
                "WHERE status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF') ORDER BY id", null
        ).use { c ->
            buildList {
                // orderColumns ends with deliver_by (index 7), so delivery_stage is 8, picked_up_at 9.
                while (c.moveToNext()) {
                    val pickedUpAt = if (c.isNull(9)) null else c.getLong(9)
                    add(Delivery(c.order(), DeliveryStage.valueOf(c.getString(8)), pickedUpAt))
                }
            }
        }

    /** The platforms that currently have an in-progress delivery. */
    fun busyPlatforms(): Set<String> =
        readableDatabase.rawQuery(
            "SELECT DISTINCT platform FROM orders " +
                "WHERE status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF')", null
        ).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }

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

    /**
     * Accepts the order for delivery, but only if its platform has no active delivery yet.
     * The platform that will be shown is passed in (orders are assigned a platform when offered),
     * and the guard matches on that same platform so each platform carries one delivery at a time.
     */
    fun acceptForDelivery(id: Long, platform: String? = null, deliverByMillis: Long? = null): Boolean =
        writableDatabase.update(
            "orders", ContentValues().apply {
                put("status", OrderStatus.ACCEPTED.name)
                put("delivery_stage", DeliveryStage.PICKUP.name)
                if (deliverByMillis != null) put("deliver_by", deliverByMillis)
                if (platform != null) put("platform", platform)
            },
            "id = ? AND status = 'PENDING' AND NOT EXISTS (" +
                "SELECT 1 FROM orders WHERE status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF') " +
                "AND platform = ?)",
            arrayOf(id.toString(), platform ?: "")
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
                val now = System.currentTimeMillis()
                // Stamp pickup time on PICKUP -> DROPOFF and delivery time on DROPOFF -> DELIVERED,
                // so a completed delivery's duration is delivered_at - picked_up_at.
                if (next == DeliveryStage.DROPOFF) put("picked_up_at", now)
                if (next == DeliveryStage.DELIVERED) put("delivered_at", now)
            },
            "id = ? AND status = 'ACCEPTED' AND delivery_stage = ?",
            arrayOf(delivery.order.id.toString(), delivery.stage.name)
        ) == 1
    }

    fun closeShiftOrders(offer: Order?, platform: String?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (offer != null) finish(offer.id, OrderStatus.CANCELLED, offer.platform)
            val active = "status = 'ACCEPTED' AND delivery_stage IN ('PICKUP', 'DROPOFF')"
            db.update(
                "orders", ContentValues().apply {
                    put("status", OrderStatus.CANCELLED.name)
                    putNull("delivery_stage")
                },
                if (platform == null) active else "$active AND platform = ? COLLATE NOCASE",
                platform?.let { arrayOf(it) }
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun earningsByDay(platform: String?): List<EarningsDay> {
        val filter = if (platform == null) "" else " AND platform = ? COLLATE NOCASE"
        return readableDatabase.rawQuery(
            "SELECT date(delivered_at / 1000, 'unixepoch', 'localtime') AS day, SUM(fee_cents), COUNT(*) " +
                "FROM orders WHERE delivery_stage = 'DELIVERED' AND delivered_at IS NOT NULL$filter " +
                "GROUP BY day ORDER BY day DESC",
            platform?.let { arrayOf(it) }
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EarningsDay(cursor.getString(0), cursor.getLong(1), cursor.getInt(2)))
            }
        }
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

    private fun midnightMillis(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Delivery time counts only completed deliveries that have both pickup and delivered stamps. */
    private val timedDelivery =
        "delivery_stage = 'DELIVERED' AND picked_up_at IS NOT NULL AND delivered_at IS NOT NULL"

    fun stats(): RiderStats {
        val db = readableDatabase
        val midnight = midnightMillis().toString()

        val headline = db.rawQuery(
            """
            SELECT
              (SELECT AVG(delivered_at - picked_up_at) FROM orders WHERE $timedDelivery AND delivered_at >= ?),
              (SELECT AVG(delivered_at - picked_up_at) FROM orders WHERE $timedDelivery),
              (SELECT MIN(delivered_at - picked_up_at) FROM orders WHERE $timedDelivery),
              COALESCE(SUM(CASE WHEN delivered_at >= ? THEN fee_cents END), 0),
              COALESCE(SUM(CASE WHEN delivery_stage = 'DELIVERED' THEN fee_cents END), 0),
              COUNT(CASE WHEN delivered_at >= ? THEN 1 END),
              COUNT(CASE WHEN delivery_stage = 'DELIVERED' THEN 1 END),
              COUNT(CASE WHEN status = 'ACCEPTED' THEN 1 END),
              COUNT(CASE WHEN status = 'REJECTED' THEN 1 END),
              COUNT(CASE WHEN status = 'EXPIRED' THEN 1 END)
            FROM orders
            """.trimIndent(), arrayOf(midnight, midnight, midnight)
        ).use { c ->
            c.moveToFirst()
            fun avg(i: Int) = if (c.isNull(i)) null else c.getDouble(i).toLong()
            Headline(
                avgToday = avg(0), avgAll = avg(1), fastest = avg(2),
                earnedToday = c.getLong(3), earnedAll = c.getLong(4),
                deliveredToday = c.getInt(5), deliveredAll = c.getInt(6),
                accepted = c.getInt(7), rejected = c.getInt(8), expired = c.getInt(9)
            )
        }

        val months = db.rawQuery(
            """
            SELECT strftime('%Y-%m', delivered_at / 1000, 'unixepoch', 'localtime') AS ym,
                   COUNT(*), COALESCE(SUM(fee_cents), 0)
            FROM orders
            WHERE delivery_stage = 'DELIVERED' AND delivered_at IS NOT NULL
            GROUP BY ym ORDER BY ym DESC LIMIT 12
            """.trimIndent(), null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val ym = c.getString(0) ?: continue
                    add(MonthlyStat(ym, monthLabel(ym), c.getInt(1), c.getLong(2)))
                }
            }
        }

        return RiderStats(
            avgDeliveryMsToday = headline.avgToday,
            avgDeliveryMsAllTime = headline.avgAll,
            fastestDeliveryMs = headline.fastest,
            earnedTodayCents = headline.earnedToday,
            earnedAllTimeCents = headline.earnedAll,
            deliveredToday = headline.deliveredToday,
            deliveredAllTime = headline.deliveredAll,
            acceptedAllTime = headline.accepted,
            rejectedAllTime = headline.rejected,
            expiredAllTime = headline.expired,
            months = months
        )
    }

    private class Headline(
        val avgToday: Long?, val avgAll: Long?, val fastest: Long?,
        val earnedToday: Long, val earnedAll: Long,
        val deliveredToday: Int, val deliveredAll: Int,
        val accepted: Int, val rejected: Int, val expired: Int
    )

    /** Turns "YYYY-MM" into a short human label like "Mar 2026". */
    private fun monthLabel(ym: String): String {
        val parts = ym.split('-')
        val monthIndex = parts.getOrNull(1)?.toIntOrNull()?.minus(1)
        val names = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val name = monthIndex?.let { names.getOrNull(it) } ?: ym
        return "$name ${parts.getOrNull(0).orEmpty()}".trim()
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
                    add(OrderRecord(c.order(), OrderStatus.valueOf(c.getString(8)),
                        c.getString(9)?.let(DeliveryStage::valueOf)))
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
