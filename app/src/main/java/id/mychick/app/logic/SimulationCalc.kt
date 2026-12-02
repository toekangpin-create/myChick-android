package id.mychick.app.logic

data class SimInput(
    val initialPopulation: Double,
    val harvestAgeDays: Double,
    val totalFeedZak: Double,
    val harvestedBirds: Double,
    val harvestedKg: Double,
    val docPricePerBird: Double,
    val feedPricePerZak: Double,
    val ovkPerBird: Double,
    val meatPricePerKg: Double
)

data class SimResult(
    val docCost: Double,
    val feedCost: Double,
    val ovkCost: Double,
    val totalCost: Double,
    val revenue: Double,
    val profit: Double,
    val profitPerBird: Double,
    val profitPerKg: Double,
    val costPerKg: Double,
    val avgWeightKg: Double,
    val fcr: Double,
    val ip: Double,
    val mortalityPct: Double,
    val deaths: Double
)

object SimulationCalc {
    const val KG_PER_ZAK = 50.0

    /** Mengembalikan null bila isian tidak valid (kosong, nol, atau panen melebihi populasi awal). */
    fun calculate(i: SimInput): SimResult? {
        if (i.initialPopulation <= 0 || i.harvestAgeDays <= 0) return null
        if (i.harvestedBirds <= 0 || i.harvestedKg <= 0) return null
        if (i.harvestedBirds > i.initialPopulation) return null

        val docCost = i.initialPopulation * i.docPricePerBird
        val feedCost = i.totalFeedZak * i.feedPricePerZak
        val ovkCost = i.initialPopulation * i.ovkPerBird
        val totalCost = docCost + feedCost + ovkCost
        val revenue = i.harvestedKg * i.meatPricePerKg
        val profit = revenue - totalCost

        val deaths = i.initialPopulation - i.harvestedBirds
        val mortality = deaths * 100.0 / i.initialPopulation
        val avgKg = i.harvestedKg / i.harvestedBirds
        val fcr = i.totalFeedZak * KG_PER_ZAK / i.harvestedKg
        val ip = if (fcr > 0) (100.0 - mortality) * avgKg / (fcr * i.harvestAgeDays) * 100.0 else 0.0

        return SimResult(
            docCost = docCost,
            feedCost = feedCost,
            ovkCost = ovkCost,
            totalCost = totalCost,
            revenue = revenue,
            profit = profit,
            profitPerBird = profit / i.harvestedBirds,
            profitPerKg = profit / i.harvestedKg,
            costPerKg = totalCost / i.harvestedKg,
            avgWeightKg = avgKg,
            fcr = fcr,
            ip = ip,
            mortalityPct = mortality,
            deaths = deaths
        )
    }
}
