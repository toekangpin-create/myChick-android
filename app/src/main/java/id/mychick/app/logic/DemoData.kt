package id.mychick.app.logic

import id.mychick.app.model.DailyRecord

/** Data contoh untuk mode demo dan tes: 18 hari, 5.000 DOC. */
object DemoData {
    const val DOC = 5000
    const val INITIAL_WEIGHT_G = 42.0

    private val weights = doubleArrayOf(
        48.0, 58.0, 72.0, 90.0, 112.0, 138.0, 170.0, 205.0, 245.0,
        290.0, 340.0, 395.0, 455.0, 520.0, 585.0, 640.0, 705.0, 770.0
    )
    private val deaths = intArrayOf(8, 6, 5, 4, 4, 3, 3, 3, 3, 3, 3, 2, 2, 1, 3, 2, 4, 3)
    private val zak = doubleArrayOf(
        2.0, 2.5, 3.0, 3.5, 4.0, 4.5, 5.0, 5.5, 5.5,
        6.0, 6.0, 6.5, 7.0, 7.0, 7.5, 8.0, 8.5, 9.0
    )

    fun records(): List<DailyRecord> = weights.indices.map { i ->
        DailyRecord(
            day = i + 1,
            avgWeightG = weights[i],
            deaths = deaths[i],
            sold = 0,
            feedZak = zak[i],
            waterLiters = zak[i] * 50.0 * 2.03
        )
    }
}
