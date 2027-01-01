package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import java.util.concurrent.atomic.AtomicBoolean

// Kept in memory, not in the database: a restart also stops the sync.
@ApplicationScoped
class RunningGarminSync {
    private val running = AtomicBoolean(false)

    val isRunning: Boolean
        get() = running.get()

    fun start(): Boolean = running.compareAndSet(false, true)

    fun end() = running.set(false)
}
