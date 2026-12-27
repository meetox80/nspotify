package android.util

object Log {
    fun w(tag: String, message: String, error: Throwable? = null) = write(tag, message, error)

    fun e(tag: String, message: String, error: Throwable? = null) = write(tag, message, error)

    private fun write(tag: String, message: String, error: Throwable?): Int {
        System.err.println("$tag: $message")
        error?.printStackTrace()
        return 0
    }
}
