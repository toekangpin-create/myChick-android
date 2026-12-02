package id.mychick.app.logic

import id.mychick.app.model.DailyRecord
import id.mychick.app.model.ProductionData

data class PerformanceResult(
    val ageDays: Int,
    val population: Int,
    val deathsTotal: Int,
    val soldTotal: Int,
    val avgWeightG: Double,
    val depletionPct: Double,
    val fcr: Double,
    val ip: Double,
    val adgG: Double,
    val feedIntakeGPerBird: Double,
    val waterIntakeMlPerBird: Double?,
    val waterToFeedRatio: Double?,
    val totalFeedZak: Double,
    val totalFeedKg: Double
)

object PerformanceCalc {
    const val KG_PER_ZAK = 50.0

    /**
     * IP = (100 - deplesi%) x bobot (kg) / (FCR x umur) x 100.
     * FCR = total pakan / (biomassa hidup + biomassa terjual).
     */
    fun compute(production: ProductionData, records: List<DailyRecord>): PerformanceResult? {
        if (production.doc <= 0 || records.isEmpty()) return null
        val sorted = records.sortedBy { it.day }
        val last = sorted.last()
        if (last.day <= 0) return null

        val deaths = sorted.sumOf { it.deaths }
        val sold = sorted.sumOf { it.sold }
        val population = production.doc - deaths - sold
        if (population <= 0) return null

        val totalFeedZak = sorted.sumOf { it.feedZak }
        val totalFeedKg = totalFeedZak * KG_PER_ZAK
        val liveKg = population * last.avgWeightG / 1000.0
        val soldKg = sorted.sumOf { it.sold * it.avgWeightG / 1000.0 }
        val biomassKg = liveKg + soldKg
        val fcr = if (biomassKg > 0) totalFeedKg / biomassKg else 0.0

        val depletion = deaths * 100.0 / production.doc
        val ip = if (fcr > 0) {
            (100.0 - depletion) * (last.avgWeightG / 1000.0) / (fcr * last.day) * 100.0
        } else 0.0
        val adg = (last.avgWeightG - production.initialWeightG) / last.day
        val feedG = last.feedZak * KG_PER_ZAK * 1000.0 / population
        val waterMl = last.waterLiters?.let { it * 1000.0 / population }
        val ratio = if (waterMl != null && feedG > 0) waterMl / feedG else null

        return PerformanceResult(
            ageDays = last.day,
            population = population,
            deathsTotal = deaths,
            soldTotal = sold,
            avgWeightG = last.avgWeightG,
            depletionPct = depletion,
            fcr = fcr,
            ip = ip,
            adgG = adg,
            feedIntakeGPerBird = feedG,
            waterIntakeMlPerBird = waterMl,
            waterToFeedRatio = ratio,
            totalFeedZak = totalFeedZak,
            totalFeedKg = totalFeedKg
        )
    }
}
