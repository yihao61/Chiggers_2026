package com.example.ridervoice.voice

internal data class ShiftSpeech(
    val started: String,
    val paused: String,
    val resumed: String,
    val ended: String,
    val pickedUp: String,
    val confirmDropoff: String,
    val cancelled: String,
    val delivered: String,
    val unavailable: String,
    val decideFirst: String,
    val mapsUnavailable: String,
    val waitingHelp: String,
    val offerHelp: String,
    val pickupHelp: String,
    val dropoffHelp: String,
    val pickupExample: String,
    val dropoffExample: String,
    val statusExample: String,
    val directionsExample: String
)

internal val RiderLanguage.shiftSpeech: ShiftSpeech
    get() = when (this) {
        RiderLanguage.ENGLISH -> ShiftSpeech(
            started = "Shift started. I'll read orders as they arrive.",
            paused = "New offers paused. Say Rider, resume when you're ready.",
            resumed = "New offers resumed.",
            ended = "Shift ended. Any active delivery is saved.",
            pickedUp = "Pickup recorded. You're ready for drop-off.",
            confirmDropoff = "Say confirm delivery to mark this order delivered, or say cancel.",
            cancelled = "Delivery confirmation cancelled.",
            delivered = "Delivery completed.",
            unavailable = "That command isn't available right now. Say Rider, help.",
            decideFirst = "Please decide the current offer first.",
            mapsUnavailable = "No maps app could open this destination.",
            waitingHelp = "Say Rider, status, pause offers, resume, or end shift.",
            offerHelp = "Say Rider, accept, reject, or repeat.",
            pickupHelp = "Say Rider, directions, repeat, or picked up.",
            dropoffHelp = "Say Rider, directions, repeat, or delivered.",
            pickupExample = "Rider, picked up",
            dropoffExample = "Rider, delivered",
            statusExample = "Rider, status",
            directionsExample = "Rider, directions"
        )
        RiderLanguage.MANDARIN -> ShiftSpeech(
            started = "已开始接单。有新订单时我会读出来。",
            paused = "已暂停新订单。准备好后，请说骑手，继续接单。",
            resumed = "已恢复接单。",
            ended = "已结束班次。进行中的配送已保存。",
            pickedUp = "已记录取餐。可以前往送达地点。",
            confirmDropoff = "请说确认送达，或说取消。",
            cancelled = "已取消送达确认。",
            delivered = "配送已完成。",
            unavailable = "当前无法执行这条指令。请说骑手，帮助。",
            decideFirst = "请先处理当前订单。",
            mapsUnavailable = "无法用地图应用打开目的地。",
            waitingHelp = "请说骑手，查看状态、暂停接单、继续接单或结束班次。",
            offerHelp = "请说骑手，接单、拒单或再说一遍。",
            pickupHelp = "请说骑手，导航、再说一遍或已取餐。",
            dropoffHelp = "请说骑手，导航、再说一遍或已送达。",
            pickupExample = "骑手，已取餐",
            dropoffExample = "骑手，已送达",
            statusExample = "骑手，查看状态",
            directionsExample = "骑手，导航"
        )
        RiderLanguage.MALAY -> ShiftSpeech(
            started = "Syif bermula. Saya akan bacakan pesanan baharu.",
            paused = "Pesanan baharu dijeda. Sebut Rider, sambung apabila sedia.",
            resumed = "Pesanan baharu disambung.",
            ended = "Syif tamat. Penghantaran aktif disimpan.",
            pickedUp = "Pengambilan direkodkan. Anda boleh ke lokasi penghantaran.",
            confirmDropoff = "Sebut sahkan penghantaran untuk menandakan pesanan selesai, atau sebut batal.",
            cancelled = "Pengesahan penghantaran dibatalkan.",
            delivered = "Penghantaran selesai.",
            unavailable = "Arahan ini belum tersedia. Sebut Rider, bantuan.",
            decideFirst = "Sila buat keputusan untuk pesanan ini dahulu.",
            mapsUnavailable = "Tiada aplikasi peta yang boleh membuka lokasi ini.",
            waitingHelp = "Sebut Rider, status, jeda pesanan, sambung atau tamat syif.",
            offerHelp = "Sebut Rider, terima, tolak atau ulang.",
            pickupHelp = "Sebut Rider, arah, ulang atau sudah ambil.",
            dropoffHelp = "Sebut Rider, arah, ulang atau sudah hantar.",
            pickupExample = "Rider, sudah ambil",
            dropoffExample = "Rider, sudah hantar",
            statusExample = "Rider, status",
            directionsExample = "Rider, arah"
        )
    }

internal fun RiderLanguage.destinationSpeech(pickup: Boolean, address: String): String = when (this) {
    RiderLanguage.ENGLISH -> if (pickup) "Pick up at $address." else "Drop off at $address."
    RiderLanguage.MANDARIN -> if (pickup) "请前往 $address 取餐。" else "请送到 $address。"
    RiderLanguage.MALAY -> if (pickup) "Ambil pesanan di $address." else "Hantar pesanan ke $address."
}

internal fun RiderLanguage.queueSpeech(queued: Int, delivered: Int): String = when (this) {
    RiderLanguage.ENGLISH -> "$queued orders in your queue. $delivered delivered today."
    RiderLanguage.MANDARIN -> "还有 $queued 个待处理订单。今天已送达 $delivered 单。"
    RiderLanguage.MALAY -> "$queued pesanan dalam giliran. $delivered selesai hari ini."
}
