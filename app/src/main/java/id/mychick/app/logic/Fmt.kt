package id.mychick.app.logic

import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

/** Format angka gaya Indonesia: titik untuk ribuan, koma untuk desimal. */
object Fmt {
    private val symbols = DecimalFormatSymbols().apply {
        decimalSeparator = ','
        groupingSeparator = '.'
    }

    fun num(value: Double, decimals: Int = 0): String {
        val pattern = if (decimals > 0) "#,##0." + "0".repeat(decimals) else "#,##0"
        val format = DecimalFormat(pattern, symbols)
        format.roundingMode = RoundingMode.HALF_UP
        return format.format(value)
    }

    fun int(value: Int): String = num(value.toDouble())

    fun rupiah(value: Double): String =
        if (value < 0) "-Rp " + num(-value) else "Rp " + num(value)

    /** 9.0 -> "9", 8.5 -> "8,5". */
    fun zak(value: Double): String =
        if (value % 1.0 == 0.0) num(value) else num(value, 1)

    /** "5.000" -> 5000.0, "4,5" -> 4.5. Titik dianggap pemisah ribuan. */
    fun parse(text: String): Double? =
        text.trim().replace(".", "").replace(',', '.').toDoubleOrNull()
}
