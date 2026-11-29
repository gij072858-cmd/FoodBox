package com.gij072858.foodbox.core.service.pantry

import com.gij072858.foodbox.core.service.nutrition.Units

/** Exact stock conversions. Nutrition's estimated weights for portions stay out of inventory. */
internal object StockUnits {
    data class UnitScale(val key: String, val factor: Double = 1.0)

    fun scale(unit: String): UnitScale = when (val canonical = Units.canonicalUnit(unit)) {
        "g" -> UnitScale("g")
        "kg" -> UnitScale("g", 1000.0)
        "jin" -> UnitScale("g", 500.0)
        "liang" -> UnitScale("g", 50.0)
        "ml" -> UnitScale("ml")
        "l" -> UnitScale("ml", 1000.0)
        else -> UnitScale(canonical ?: unit.trim().lowercase())
    }

    fun convert(amount: Double, from: String, to: String): Double? {
        val source = scale(from)
        val destination = scale(to)
        return if (source.key == destination.key) amount * source.factor / destination.factor else null
    }
}
