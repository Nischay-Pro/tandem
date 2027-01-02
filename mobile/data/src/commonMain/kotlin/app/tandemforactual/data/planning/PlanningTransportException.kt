package app.tandemforactual.data.planning

/** A transport failure that can leave a planning message queued for a later sync. */
open class PlanningTransportException(
    message: String,
) : IllegalStateException(message)
