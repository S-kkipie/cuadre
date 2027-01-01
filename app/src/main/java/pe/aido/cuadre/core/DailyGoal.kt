package pe.aido.cuadre.core

/** Optional daily income goal. Stored in cents; 0 (or less) means "no goal" and shows nothing. */
object DailyGoal {
    data class Progress(val total: Double, val goal: Double, val fraction: Float, val remaining: Double, val reached: Boolean)

    fun progress(total: Double, goalCents: Long): Progress? {
        if (goalCents <= 0) return null
        val goal = goalCents / 100.0
        return Progress(
            total = total,
            goal = goal,
            fraction = (total / goal).toFloat().coerceIn(0f, 1f),
            remaining = (goal - total).coerceAtLeast(0.0),
            reached = total >= goal,
        )
    }
}
