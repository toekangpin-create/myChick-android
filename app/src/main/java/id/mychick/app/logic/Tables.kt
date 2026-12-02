package id.mychick.app.logic

import id.mychick.app.model.StrainRow
import id.mychick.app.model.StrainTable

/** Tabel target suhu per umur (acuan umum ayam pedaging) untuk layar Siklus. */
object CycleTable {
    /** Dipakai hanya untuk bar progres di layar Siklus. Ubah sesuai target panenmu. */
    const val REFERENCE_HARVEST_DAY = 35

    data class Row(val fromDay: Int, val toDay: Int?, val minC: Double, val maxC: Double) {
        val dayLabel: String
            get() = if (toDay == null) "$fromDay – panen" else "$fromDay – $toDay"
        val tempLabel: String
            get() = "${minC.toInt()} – ${maxC.toInt()} °C"
    }

    val rows: List<Row> = listOf(
        Row(1, 7, 32.0, 34.0),
        Row(8, 14, 29.0, 31.0),
        Row(15, 21, 26.0, 28.0),
        Row(22, 28, 24.0, 26.0),
        Row(29, null, 22.0, 24.0)
    )

    fun rowFor(ageDays: Int): Row? = rows.lastOrNull { ageDays >= it.fromDay }
}

/**
 * Tabel cadangan bila HMI belum mengirim standar strain.
 * Standar sebenarnya dibaca dari memori HMI (pesan "strain").
 */
object DefaultStrain {
    val table = StrainTable(
        name = "Acuan umum (cadangan)",
        rows = listOf(
            StrainRow(1, 42.0, 13.0),
            StrainRow(7, 190.0, 40.0),
            StrainRow(14, 470.0, 75.0),
            StrainRow(21, 920.0, 115.0),
            StrainRow(28, 1450.0, 150.0),
            StrainRow(35, 2100.0, 180.0),
            StrainRow(42, 2750.0, 200.0)
        )
    )
}
