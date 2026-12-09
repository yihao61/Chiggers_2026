package com.example.ridervoice.orders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartRoutingTest {
    private val minute = 60_000L

    private fun order(id: Long, stage: DeliveryStage, deadline: Long? = 35) =
        Delivery(Order(id, "Demo", "Restaurant", "P$id", "D$id", 500, 1000,
            deliverByMillis = deadline?.times(minute)), stage)

    private fun route(vararg deliveries: Delivery, legs: Map<Pair<String?, String>, Long>): RoutePlan =
        checkNotNull(SmartRouting.plan(SmartRouting.stops(deliveries.toList()), 0L) { from, to ->
            (legs[from?.delivery?.destination to to.delivery.destination] ?: 12L) * minute
        })

    private fun RoutePlan.sequence() = stops.map { it.delivery.destination }

    @Test fun threeOrdersCanCollectAllPickupsBeforeDelivering() {
        val plan = route(
            order(1, DeliveryStage.PICKUP, 60),
            order(2, DeliveryStage.PICKUP, 60),
            order(3, DeliveryStage.PICKUP, 60),
            legs = mapOf((null to "P2") to 1L, ("P2" to "P3") to 1L, ("P3" to "P1") to 1L,
                ("P1" to "D3") to 1L, ("D3" to "D2") to 1L, ("D2" to "D1") to 1L)
        )
        assertEquals(listOf("P2", "P3", "P1", "D3", "D2", "D1"), plan.sequence())
        assertTrue(plan.atRiskOrderIds.isEmpty())
    }

    @Test fun tightOnboardDeadlineRejectsNearbyPickupDetour() {
        val plan = route(order(1, DeliveryStage.DROPOFF, 8), order(2, DeliveryStage.PICKUP),
            legs = mapOf((null to "P2") to 1L, ("P2" to "D1") to 2L, (null to "D1") to 3L,
                ("D1" to "P2") to 6L, ("P2" to "D2") to 2L))
        assertEquals(listOf("D1", "P2", "D2"), plan.sequence())
        assertTrue(checkNotNull(plan.minimumSlack) >= 0)
    }

    @Test fun nearbyStopsFavorCollectingBothFirst() {
        val plan = route(order(1, DeliveryStage.PICKUP), order(2, DeliveryStage.PICKUP),
            legs = mapOf((null to "P1") to 1L, ("P1" to "P2") to 1L,
                ("P2" to "D1") to 3L, ("D1" to "D2") to 1L))
        assertEquals(listOf("P1", "P2", "D1", "D2"), plan.sequence())
    }

    @Test fun oppositeDirectionsCanFavorCompletingTheSecondOrderFirst() {
        val plan = route(order(1, DeliveryStage.PICKUP), order(2, DeliveryStage.PICKUP, 13),
            legs = mapOf((null to "P2") to 2L, ("P2" to "D2") to 2L,
                ("D2" to "P1") to 9L, ("P1" to "D1") to 2L))
        assertEquals(listOf("P2", "D2", "P1", "D1"), plan.sequence())
    }

    @Test fun lateAndUnknownDeadlinesAreDistinguishable() {
        val plan = route(order(1, DeliveryStage.DROPOFF, 2), order(2, DeliveryStage.DROPOFF, null),
            legs = mapOf((null to "D1") to 4L, (null to "D2") to 1L))
        assertEquals("D1", plan.sequence().first())
        assertTrue(checkNotNull(plan.minimumSlack) < 0)
        assertFalse(plan.deadlinesKnown)
    }

    @Test fun restaurantReadinessCanMakeDeliveringOnboardOrderFirstFaster() {
        val pickup = order(2, DeliveryStage.PICKUP).let {
            it.copy(order = it.order.copy(readyAtMillis = 10 * minute))
        }
        val plan = route(order(1, DeliveryStage.DROPOFF), pickup,
            legs = mapOf((null to "P2") to 1L, (null to "D1") to 2L,
                ("P2" to "D1") to 2L, ("D1" to "P2") to 2L, ("P2" to "D2") to 2L))
        assertEquals(listOf("D1", "P2", "D2"), plan.sequence())
    }
}
