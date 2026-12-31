package dev.rotalexdev.anything.preview.engine.corpus

/**
 * Deterministic PRNG (SplitMix64) for fuzzing: same seed, same mutation
 * sequence, on every machine and Kotlin version. `kotlin.random.Random`
 * does not guarantee cross-version sequence stability, and a fuzz failure
 * that cannot be replayed from its seed is worthless.
 */
public class SeededRandom(seed: Long) {
    private var state: Long = seed

    public fun nextLong(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr 30)) * MIX_MULTIPLIER_1
        z = (z xor (z ushr 27)) * MIX_MULTIPLIER_2
        return z xor (z ushr 31)
    }

    /** Uniform in [0, bound). */
    public fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        val mask = bound - 1
        if (bound and mask == 0) return (nextLong() and mask.toLong()).toInt()
        var candidate = (nextLong() ushr 1) % bound
        while (candidate < 0) candidate += bound
        return candidate.toInt()
    }

    public fun nextBoolean(): Boolean = nextLong() < 0

    public fun nextDouble(): Double = (nextLong() ushr 11).toDouble() / DOUBLE_UNIT

    public fun <T> pick(items: List<T>): T {
        require(items.isNotEmpty()) { "cannot pick from an empty list" }
        return items[nextInt(items.size)]
    }

    public fun <T> shuffled(items: List<T>): List<T> {
        val result = items.toMutableList()
        for (index in result.lastIndex downTo 1) {
            val swap = nextInt(index + 1)
            val temp = result[index]
            result[index] = result[swap]
            result[swap] = temp
        }
        return result
    }

    private companion object {
        const val GOLDEN_GAMMA: Long = -7046029254386353131L
        const val MIX_MULTIPLIER_1: Long = -4658895280553007687L
        const val MIX_MULTIPLIER_2: Long = -7723592293110705685L
        const val DOUBLE_UNIT: Double = 9007199254740992.0
    }
}
