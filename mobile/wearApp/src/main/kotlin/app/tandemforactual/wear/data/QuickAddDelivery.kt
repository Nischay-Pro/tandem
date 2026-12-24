package app.tandemforactual.wear.data

/** Where a new quick add ended up: with the phone, waiting on the watch, or turned away because the watch is full isn't linked or has no summary from the phone yet; HELD is saved but kept only if the phone is linked again to the same budget. */
enum class QuickAddDelivery { SENT, SAVED, HELD, FULL, UNLINKED, NOT_READY }
