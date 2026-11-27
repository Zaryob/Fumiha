package io.github.zaryob.fumiha

internal class FrontLightSteps(values: List<Int>) {
    private val levels = values.distinct().sorted()
    val lastIndex: Int get() = levels.lastIndex

    fun nearest(value: Int): Int? = levels.indices.minByOrNull { kotlin.math.abs(levels[it].toLong() - value) }

    fun at(index: Int): Int? = if (levels.isEmpty()) null else levels[index.coerceIn(levels.indices)]
}

internal data class FrontLightLevel(val index: Int, val maxIndex: Int)
