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
    val directionsExample: String,
    /** Asks the rider which platform a delivery command is about, when several are active. */
    val whichPlatform: String,
    /** Says that the named platform has no active delivery right now. */
    val noPlatformDelivery: String,
    /** Says that an in-progress delivery was cancelled because the shift ended. */
    val deliveryCancelled: String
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
            directionsExample = "Rider, directions",
            whichPlatform = "You have more than one delivery. Say which platform, for example Rider, Grab delivered.",
            noPlatformDelivery = "You have no active delivery on that platform.",
            deliveryCancelled = "Your active delivery has been cancelled and freed for another rider."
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
            directionsExample = "骑手，导航",
            whichPlatform = "你有不止一个配送。请说明是哪个平台，例如骑手，Grab 已送达。",
            noPlatformDelivery = "该平台目前没有进行中的配送。",
            deliveryCancelled = "进行中的配送已取消，并已释放给其他骑手。"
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
            directionsExample = "Rider, arah",
            whichPlatform = "Anda ada lebih daripada satu penghantaran. Sebut platform yang mana, contohnya Rider, Grab sudah hantar.",
            noPlatformDelivery = "Tiada penghantaran aktif pada platform itu.",
            deliveryCancelled = "Penghantaran aktif anda telah dibatalkan dan dibebaskan untuk penunggang lain."
        )
        RiderLanguage.TAMIL -> ShiftSpeech(
            started = "ஷிப்ட் தொடங்கியது. புதிய ஆர்டர்கள் வந்ததும் வாசிப்பேன்.",
            paused = "புதிய ஆர்டர்கள் இடைநிறுத்தப்பட்டுள்ளன. தயாரானதும் ஓட்டுநர், தொடரவும் என்று சொல்லுங்கள்.",
            resumed = "புதிய ஆர்டர்கள் மீண்டும் வரும்.",
            ended = "ஷிப்ட் முடிந்தது. நடப்பில் உள்ள விநியோகம் சேமிக்கப்பட்டது.",
            pickedUp = "ஆர்டரை எடுத்தது பதிவானது. விநியோக முகவரிக்குச் செல்லுங்கள்.",
            confirmDropoff = "முடிக்க விநியோகத்தை உறுதிசெய் என்று சொல்லுங்கள். இல்லையெனில் ரத்து செய் என்று சொல்லுங்கள்.",
            cancelled = "விநியோக உறுதிப்படுத்தல் ரத்து செய்யப்பட்டது.",
            delivered = "விநியோகம் முடிந்தது.",
            unavailable = "இப்போது இந்தக் கட்டளையைச் செய்ய முடியாது. ஓட்டுநர், உதவி என்று சொல்லுங்கள்.",
            decideFirst = "முதலில் தற்போதைய ஆர்டரைப் பற்றி முடிவு செய்யுங்கள்.",
            mapsUnavailable = "இந்த முகவரியை எந்த வரைபடச் செயலியிலும் திறக்க முடியவில்லை.",
            waitingHelp = "ஓட்டுநர் என்று சொல்லி, நிலை, ஆர்டர்களை நிறுத்து, தொடரவும் அல்லது ஷிப்டை முடி என்று சொல்லுங்கள்.",
            offerHelp = "ஓட்டுநர் என்று சொல்லி, ஏற்று, நிராகரி அல்லது மீண்டும் சொல் என்று சொல்லுங்கள்.",
            pickupHelp = "ஓட்டுநர் என்று சொல்லி, வழி, மீண்டும் சொல் அல்லது எடுத்துவிட்டேன் என்று சொல்லுங்கள்.",
            dropoffHelp = "ஓட்டுநர் என்று சொல்லி, வழி, மீண்டும் சொல் அல்லது கொடுத்துவிட்டேன் என்று சொல்லுங்கள்.",
            pickupExample = "ஓட்டுநர், எடுத்துவிட்டேன்",
            dropoffExample = "ஓட்டுநர், கொடுத்துவிட்டேன்",
            statusExample = "ஓட்டுநர், நிலை",
            directionsExample = "ஓட்டுநர், வழி",
            whichPlatform = "உங்களிடம் ஒன்றுக்கு மேற்பட்ட விநியோகங்கள் உள்ளன. எந்த தளம் எனச் சொல்லுங்கள், எடுத்துக்காட்டாக ஓட்டுநர், Grab கொடுத்துவிட்டேன்.",
            noPlatformDelivery = "அந்தத் தளத்தில் தற்போது விநியோகம் எதுவும் இல்லை.",
            deliveryCancelled = "உங்கள் நடப்பு விநியோகம் ரத்து செய்யப்பட்டு மற்றொரு ஓட்டுநருக்கு விடுவிக்கப்பட்டது."
        )
    }

internal fun RiderLanguage.destinationSpeech(pickup: Boolean, address: String): String = when (this) {
    RiderLanguage.ENGLISH -> if (pickup) "Pick up at $address." else "Drop off at $address."
    RiderLanguage.MANDARIN -> if (pickup) "请前往 $address 取餐。" else "请送到 $address。"
    RiderLanguage.MALAY -> if (pickup) "Ambil pesanan di $address." else "Hantar pesanan ke $address."
    RiderLanguage.TAMIL -> if (pickup) "$address என்ற முகவரியில் ஆர்டரை எடுங்கள்." else "$address என்ற முகவரியில் ஆர்டரை வழங்குங்கள்."
}

internal fun RiderLanguage.deliverySummarySpeech(delivered: Int): String = when (this) {
    RiderLanguage.ENGLISH -> if (delivered == 1) "You delivered one order today." else "You delivered $delivered orders today."
    RiderLanguage.MANDARIN -> "今天已送达 $delivered 单。"
    RiderLanguage.MALAY -> "Hari ini, $delivered pesanan selesai."
    RiderLanguage.TAMIL -> "இன்று $delivered ஆர்டர்களை வழங்கியுள்ளீர்கள்."
}
