package com.example.ridervoice.orders

internal data class RouteStop(val delivery: Delivery) {
    val isPickup get() = delivery.stage == DeliveryStage.PICKUP
    val address get() = delivery.destination + ", Singapore"
}

internal data class RoutePlan(
    val stops: List<RouteStop>,
    val finishMillis: Long,
    val minimumSlack: Long?,
    val deadlinesKnown: Boolean,
    val atRiskOrderIds: Set<Long>
)

internal object SmartRouting {
    private const val BUFFER = 3 * 60_000L
    private const val STOP_SERVICE = 2 * 60_000L
    private const val CLOSE_FINISH = 30_000L

    fun stops(deliveries: List<Delivery>): List<RouteStop> = deliveries.flatMap {
        when (it.stage) {
            DeliveryStage.PICKUP -> listOf(RouteStop(it), RouteStop(it.copy(stage = DeliveryStage.DROPOFF)))
            DeliveryStage.DROPOFF -> listOf(RouteStop(it))
            DeliveryStage.DELIVERED -> emptyList()
        }
    }

    fun plan(stops: List<RouteStop>, now: Long, travel: (RouteStop?, RouteStop) -> Long?): RoutePlan? {
        if (stops.isEmpty()) return null
        val candidates = mutableListOf<RoutePlan>()
        val known = stops.filterNot { it.isPickup }.all { it.delivery.order.deliverByMillis != null }

        fun visit(path: List<RouteStop>, remaining: List<RouteStop>, time: Long, slack: Long?, risk: Set<Long>) {
            if (remaining.isEmpty()) {
                candidates += RoutePlan(path, time, slack, known, risk)
                return
            }
            for (stop in remaining) {
                val order = stop.delivery.order
                if (!stop.isPickup && remaining.any { it.isPickup && it.delivery.order.id == order.id }) continue
                val duration = travel(path.lastOrNull(), stop) ?: continue
                val arrival = time + duration
                val start = if (stop.isPickup) maxOf(arrival, order.readyAtMillis ?: arrival) else arrival
                val completed = start + STOP_SERVICE
                val deadline = if (stop.isPickup) order.pickupByMillis else order.deliverByMillis
                val stopSlack = deadline?.minus(completed)?.minus(BUFFER)
                val nextSlack = if (stopSlack == null) slack else minOf(slack ?: stopSlack, stopSlack)
                val nextRisk = if (stopSlack != null && stopSlack < 0) risk + order.id else risk
                visit(path + stop, remaining - stop, completed, nextSlack, nextRisk)
            }
        }

        visit(emptyList(), stops, now, null, emptySet())
        val feasible = candidates.filter { (it.minimumSlack ?: 0) >= 0 }
        if (feasible.isNotEmpty()) {
            val fastest = feasible.minOf { it.finishMillis }
            return feasible.filter { it.finishMillis <= fastest + CLOSE_FINISH }
                .minWithOrNull(compareByDescending<RoutePlan> { it.minimumSlack ?: Long.MIN_VALUE }
                    .thenBy { it.finishMillis })
        }
        return candidates.minWithOrNull(compareByDescending<RoutePlan> { it.minimumSlack }
            .thenBy { it.finishMillis })
    }
}
