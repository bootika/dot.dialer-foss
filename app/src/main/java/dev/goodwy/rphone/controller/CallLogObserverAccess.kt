package dev.goodwy.rphone.controller

/** Serializes the observer state on the main thread. A platform refusal is retried on refresh. */
internal class CallLogObserverAccess(
    private val canRead: () -> Boolean,
    private val register: () -> Unit,
    private val unregister: () -> Unit,
    private val onFailure: (RuntimeException) -> Unit,
) {
    var registered: Boolean = false
        private set

    fun update(): Boolean {
        if (!canRead()) {
            close()
            return false
        }
        if (!registered) {
            try {
                register()
                registered = true
            } catch (denial: SecurityException) {
                onFailure(denial)
                return false
            }
        }
        return true
    }

    fun close() {
        if (!registered) return
        registered = false
        try {
            unregister()
        } catch (denial: SecurityException) {
            onFailure(denial)
        } catch (alreadyRemoved: IllegalArgumentException) {
            onFailure(alreadyRemoved)
        }
    }
}
