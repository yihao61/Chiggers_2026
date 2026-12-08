package com.example.ridervoice

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ridervoice.orders.OrderDb
import com.example.ridervoice.orders.OrderStatus
import com.example.ridervoice.orders.OrderTotals
import com.example.ridervoice.orders.formatCents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OrderDbInstrumentedTest {
    @Test
    fun upgradesMainBranchOrdersWithoutChangingTheirDecisionsOrFees() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "legacy-test-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { legacy ->
                legacy.execSQL(
                    "CREATE TABLE orders (id INTEGER PRIMARY KEY AUTOINCREMENT, platform TEXT, restaurant TEXT, " +
                        "pickup TEXT, dropoff TEXT, fee_cents INTEGER, distance_m INTEGER, status TEXT)"
                )
                legacy.execSQL(
                    "INSERT INTO orders VALUES (1, 'Green', 'Sample', 'Bedok', 'Tampines', 720, 3200, 'ACCEPTED'), " +
                        "(2, 'Pink', 'Sample', 'Punggol', 'Sengkang', 540, 2100, 'PENDING')"
                )
                legacy.version = 1
            }
            OrderDb(context, name).use { db ->
                assertEquals(OrderTotals(1, 0, 0, 1, 720), db.totals())
                val record = db.orderHistory().single()
                assertEquals(OrderStatus.ACCEPTED, record.status)
                assertEquals("Green", record.order.platform)
                assertEquals(null, db.activeDelivery())
                val next = checkNotNull(db.nextPending())
                assertTrue(db.acceptForDelivery(next.id, "Grab"))
                assertEquals("Grab", db.activeDelivery()?.order?.platform)
                assertEquals(OrderTotals(2, 0, 0, 0, 1260), db.totals())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun earningsPersistAndResetWithAcceptedOrdersOnly() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "earnings-test-${UUID.randomUUID()}.db"
        try {
            OrderDb(context, name).use { db ->
                assertEquals(OrderTotals(0, 0, 0, 8, 0), db.totals())
                val first = checkNotNull(db.nextPending())
                assertTrue(db.finish(first.id, OrderStatus.ACCEPTED))
                assertFalse(db.finish(first.id, OrderStatus.REJECTED))
                assertTrue(db.finish(checkNotNull(db.nextPending()).id, OrderStatus.ACCEPTED))
                assertTrue(db.finish(checkNotNull(db.nextPending()).id, OrderStatus.REJECTED))
                assertTrue(db.finish(checkNotNull(db.nextPending()).id, OrderStatus.EXPIRED))
                assertEquals(OrderTotals(2, 1, 1, 4, 1260), db.totals())
            }
            OrderDb(context, name).use { db ->
                assertEquals(OrderTotals(2, 1, 1, 4, 1260), db.totals())
                assertEquals("$12.60", formatCents(db.totals().earnedCents))
                db.reset()
                assertEquals(OrderTotals(0, 0, 0, 8, 0), db.totals())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
