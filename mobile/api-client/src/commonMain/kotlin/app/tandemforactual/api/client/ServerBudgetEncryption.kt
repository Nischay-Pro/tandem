package app.tandemforactual.api.client

/** How Actual's server encrypts a budget, as the server says now. */
enum class ServerBudgetEncryption {
    /** Not encrypted. */
    OFF,

    /** Encrypted with the key this device has the budget open with. */
    THIS_KEY,

    /** Encrypted with a key this device doesn't have open: a newer password, or the budget isn't unlocked here. */
    OTHER_KEY,
}
