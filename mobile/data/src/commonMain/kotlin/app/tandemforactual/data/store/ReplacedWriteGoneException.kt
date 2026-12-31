package app.tandemforactual.data.store

/** The rejected transaction a save was to replace was already replaced, sent again or removed. */
class ReplacedWriteGoneException : IllegalStateException("The rejected transaction is no longer waiting for review")
