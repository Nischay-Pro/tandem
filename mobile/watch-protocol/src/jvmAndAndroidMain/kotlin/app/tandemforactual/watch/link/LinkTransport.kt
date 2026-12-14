package app.tandemforactual.watch.link

/** The reading end of a byte stream. */
interface LinkInput {
    /** Reads up to [length] bytes into [buffer] from [offset], returning how many, or -1 once the stream has ended. */
    suspend fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int
}

/** The writing end of a byte stream; a closed stream fails with [LinkException]. */
interface LinkOutput {
    suspend fun write(bytes: ByteArray)
}

/** One open byte stream between the watch and the phone. */
interface LinkConnection : AutoCloseable {
    val input: LinkInput
    val output: LinkOutput

    override fun close()
}

/** How the watch reaches the phone, such as an RFCOMM socket. */
interface LinkTransport {
    suspend fun open(): LinkConnection
}
