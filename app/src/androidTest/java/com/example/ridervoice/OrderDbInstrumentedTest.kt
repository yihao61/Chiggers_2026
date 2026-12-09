package com.example.ridervoice

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ridervoice.orders.DeliveryStage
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
    fun platformShiftEndsOnlyItsOrdersAndPreservesCompletedEarnings() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "platform-shift-${UUID.randomUUID()}.db"
        try {
            OrderDb(context, name).use { db ->
                val (first, second, pending, other) = db.somePending(4)
                assertTrue(db.acceptForDelivery(first.id, "Grab"))
                assertTrue(db.acceptForDelivery(second.id, "Foodpanda"))
                val completed = db.activeDeliveries().single { it.order.id == first.id }
                assertTrue(db.advance(completed))
                assertTrue(db.advance(completed.copy(stage = DeliveryStage.DROPOFF)))

                assertTrue(db.acceptForDelivery(other.id, "Grab"))
                db.closeShiftOrders(pending.copy(platform = "Foodpanda"), "Foodpanda")
                assertEquals(other.id, db.activeDeliveries().single().order.id)
                assertEquals(null, db.pendingOrder(pending.id))
                assertEquals(first.feeCents.toLong(), db.earningsByDay(null).sumOf { it.cents })
                assertEquals(first.feeCents.toLong(), db.earningsByDay("Grab").sumOf { it.cents })
                assertTrue(db.earningsByDay("Foodpanda").isEmpty())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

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
    fun allowsOneActiveDeliveryPerPlatformAtATime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "per-platform-test-${UUID.randomUUID()}.db"
        try {
            OrderDb(context, name).use { db ->
                val first = checkNotNull(db.nextPending())
                val second = checkNotNull(db.somePending(SEED_ORDERS).firstOrNull { it.id != first.id })
                val third = checkNotNull(
                    db.somePending(SEED_ORDERS).firstOrNull { it.id != first.id && it.id != second.id }
                )

                // One active Grab delivery.
                assertTrue(db.acceptForDelivery(first.id, "Grab"))
                // A second Grab is refused while the first Grab is still active.
                assertFalse(db.acceptForDelivery(second.id, "Grab"))
                // A different platform is allowed at the same time.
                assertTrue(db.acceptForDelivery(third.id, "Foodpanda"))

                assertEquals(setOf("Grab", "Foodpanda"), db.busyPlatforms())
                assertEquals(2, db.activeDeliveries().size)

                // Completing the Grab delivery frees that platform for a new Grab order.
                val grab = checkNotNull(db.activeDeliveries().firstOrNull { it.order.platform == "Grab" })
                assertTrue(db.advance(grab))                              // PICKUP -> DROPOFF
                assertTrue(db.advance(grab.copy(stage = DeliveryStage.DROPOFF))) // DROPOFF -> DELIVERED
                assertEquals(setOf("Foodpanda"), db.busyPlatforms())
                assertTrue(db.acceptForDelivery(second.id, "Grab"))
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
            var expectedEarned = 0L
            OrderDb(context, name).use { db ->
                assertEquals(OrderTotals(0, 0, 0, SEED_ORDERS, 0), db.totals())
                // Offers are random, so capture each order's own fee rather than assuming which one.
                val first = checkNotNull(db.nextPending())
                assertTrue(db.finish(first.id, OrderStatus.ACCEPTED))
                expectedEarned += first.feeCents
                assertFalse(db.finish(first.id, OrderStatus.REJECTED))
                val second = checkNotNull(db.nextPending())
                assertTrue(db.finish(second.id, OrderStatus.ACCEPTED))
                expectedEarned += second.feeCents
                assertTrue(db.finish(checkNotNull(db.nextPending()).id, OrderStatus.REJECTED))
                assertTrue(db.finish(checkNotNull(db.nextPending()).id, OrderStatus.EXPIRED))
                assertEquals(OrderTotals(2, 1, 1, SEED_ORDERS - 4, expectedEarned), db.totals())
            }
            OrderDb(context, name).use { db ->
                assertEquals(OrderTotals(2, 1, 1, SEED_ORDERS - 4, expectedEarned), db.totals())
                assertEquals(formatCents(expectedEarned), formatCents(db.totals().earnedCents))
                db.reset()
                assertEquals(OrderTotals(0, 0, 0, SEED_ORDERS, 0), db.totals())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun statsRecordDeliveryTimeAndRollUpEarningsAndCounts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "stats-test-${UUID.randomUUID()}.db"
        try {
            OrderDb(context, name).use { db ->
                // No deliveries yet: times are null, counts and months empty.
                db.stats().let { s ->
                    assertEquals(null, s.avgDeliveryMsAllTime)
                    assertEquals(0, s.deliveredAllTime)
                    assertTrue(s.months.isEmpty())
                }

                val order = checkNotNull(db.nextPending())
                assertTrue(db.acceptForDelivery(order.id, "Grab"))
                assertTrue(db.finish(checkNotNull(db.somePending(5).first { it.id != order.id }).id, OrderStatus.REJECTED))
                val pickup = db.activeDeliveries().single()
                assertEquals(DeliveryStage.PICKUP, pickup.stage)
                assertTrue(db.advance(pickup))                                   // stamps picked_up_at
                val dropoff = db.activeDeliveries().single()
                assertEquals(DeliveryStage.DROPOFF, dropoff.stage)
                assertTrue(dropoff.pickedUpAt != null && dropoff.pickedUpAt!! > 0)
                assertTrue(db.advance(dropoff))                                  // stamps delivered_at

                db.stats().let { s ->
                    assertEquals(1, s.deliveredAllTime)
                    assertEquals(1, s.deliveredToday)
                    assertEquals(order.feeCents.toLong(), s.earnedAllTimeCents)
                    assertEquals(1, s.acceptedAllTime)
                    assertEquals(1, s.rejectedAllTime)
                    assertTrue("avg should be recorded", s.avgDeliveryMsAllTime != null)
                    assertTrue(checkNotNull(s.avgDeliveryMsAllTime) >= 0)
                    assertEquals(s.avgDeliveryMsAllTime, s.fastestDeliveryMs)
                    assertEquals(1, s.months.size)
                    assertEquals(1, s.months.single().deliveries)
                    assertEquals(order.feeCents.toLong(), s.months.single().earnedCents)
                    assertEquals(0.5, checkNotNull(s.acceptanceRate), 0.0001)
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private companion object {
        const val SEED_ORDERS = 40
    }
}
