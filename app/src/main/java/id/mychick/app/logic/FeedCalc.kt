package id.mychick.app.logic

import id.mychick.app.model.StrainRow
import kotlin.math.ceil
import kotlin.math.min

/**
 * Kalkulator pakan memakai tabel standar strain yang dibaca dari memori HMI.
 * Nilai di antara dua baris tabel dihitung dengan interpolasi linear.
 */
object FeedCalc {
    const val KG_PER_ZAK = 50.0

    data class Estimate(
        val gramsPerBird: Double,
        val totalKg: Double,
        val zak: Double,
        val zakRoundedUp: Int,
        val zakNext7Days: Double,
        val equivalentAgeDays: Double
    )

    fun byAge(rows: List<StrainRow>, ageDays: Double, population: Int): Estimate? {
        if (rows.size < 2 || population <= 0) return null
        val sorted = rows.sortedBy { it.ageDays }
        val maxAge = sorted.last().ageDays.toDouble()
        val grams = feedAtAge(sorted, ageDays)
        val kg = grams * population / 1000.0
        val zak = kg / KG_PER_ZAK
        var week = 0.0
        for (d in 0..6) {
            week += feedAtAge(sorted, min(maxAge, ageDays + d)) * population / 1000.0 / KG_PER_ZAK
        }
        return Estimate(grams, kg, zak, ceil(zak).toInt(), week, ageDays)
    }

    fun byWeight(rows: List<StrainRow>, weightG: Double, population: Int): Estimate? {
        val age = ageForWeight(rows, weightG) ?: return null
        return byAge(rows, age, population)
    }

    fun feedAtAge(sortedRows: List<StrainRow>, ageDays: Double): Double =
        interpolate(
            sortedRows.map { it.ageDays.toDouble() },
            sortedRows.map { it.feedG },
            ageDays
        )

    fun ageForWeight(rows: List<StrainRow>, weightG: Double): Double? {
        if (rows.size < 2) return null
        val sorted = rows.sortedBy { it.ageDays }
        return interpolate(
            sorted.map { it.weightG },
            sorted.map { it.ageDays.toDouble() },
            weightG
        )
    }

    private fun interpolate(xs: List<Double>, ys: List<Double>, x: Double): Double {
        if (xs.isEmpty()) return 0.0
        if (x <= xs.first()) return ys.first()
        for (i in 1 until xs.size) {
            if (x <= xs[i]) {
                val t = (x - xs[i - 1]) / (xs[i] - xs[i - 1])
                return ys[i - 1] + t * (ys[i] - ys[i - 1])
            }
        }
        return ys.last()
    }
}
