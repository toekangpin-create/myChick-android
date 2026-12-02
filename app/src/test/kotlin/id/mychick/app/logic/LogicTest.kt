package id.mychick.app.logic

import id.mychick.app.model.ProductionData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LogicTest {

    @Test
    fun simulasi_sesuaiContohDiKanvas() {
        val r = SimulationCalc.calculate(
            SimInput(
                initialPopulation = 5000.0, harvestAgeDays = 32.0, totalFeedZak = 275.0,
                harvestedBirds = 4800.0, harvestedKg = 8880.0,
                docPricePerBird = 7000.0, feedPricePerZak = 420000.0,
                ovkPerBird = 1200.0, meatPricePerKg = 21000.0
            )
        )
        assertNotNull(r)
        r!!
        assertEquals(35_000_000.0, r.docCost, 0.5)
        assertEquals(115_500_000.0, r.feedCost, 0.5)
        assertEquals(6_000_000.0, r.ovkCost, 0.5)
        assertEquals(156_500_000.0, r.totalCost, 0.5)
        assertEquals(186_480_000.0, r.revenue, 0.5)
        assertEquals(29_980_000.0, r.profit, 0.5)
        assertEquals(6246.0, r.profitPerBird, 0.5)
        assertEquals(3376.0, r.profitPerKg, 0.5)
        assertEquals(17624.0, r.costPerKg, 0.5)
        assertEquals(4.0, r.mortalityPct, 0.001)
        assertEquals(1.55, r.fcr, 0.005)
        assertEquals(358.0, r.ip, 0.5)
    }

    @Test
    fun simulasi_tidakValid() {
        val base = SimInput(5000.0, 32.0, 275.0, 4800.0, 8880.0, 7000.0, 420000.0, 1200.0, 21000.0)
        assertNull(SimulationCalc.calculate(base.copy(harvestedBirds = 5100.0)))
        assertNull(SimulationCalc.calculate(base.copy(harvestedKg = 0.0)))
    }

    @Test
    fun performa_hari18() {
        val r = PerformanceCalc.compute(
            ProductionData("2026-10-31", DemoData.DOC, DemoData.INITIAL_WEIGHT_G),
            DemoData.records()
        )
        assertNotNull(r)
        r!!
        assertEquals(18, r.ageDays)
        assertEquals(4938, r.population)
        assertEquals(62, r.deathsTotal)
        assertEquals(101.0, r.totalFeedZak, 0.001)
        assertEquals(1.24, r.depletionPct, 0.001)
        assertEquals(1.33, r.fcr, 0.005)
        assertEquals(318.0, r.ip, 0.6)
        assertEquals(40.4, r.adgG, 0.05)
    }

    @Test
    fun kalkulatorPakan_umur18() {
        val e = FeedCalc.byAge(DefaultStrain.table.rows, 18.0, 4938)
        assertNotNull(e)
        e!!
        assertEquals(97.86, e.gramsPerBird, 0.01)
        assertEquals(9.66, e.zak, 0.01)
        assertEquals(10, e.zakRoundedUp)
    }

    @Test
    fun kalkulatorPakan_bobotSetaraUmur() {
        val e = FeedCalc.byWeight(DefaultStrain.table.rows, 470.0, 5000)
        assertNotNull(e)
        assertEquals(14.0, e!!.equivalentAgeDays, 0.001)
    }

    @Test
    fun format_gayaIndonesia() {
        assertEquals("29.980.000", Fmt.num(29_980_000.0))
        assertEquals("1,33", Fmt.num(1.3281, 2))
        assertEquals("Rp 6.246", Fmt.rupiah(6245.83))
        assertEquals("8,5", Fmt.zak(8.5))
        assertEquals("9", Fmt.zak(9.0))
        assertEquals(5000.0, Fmt.parse("5.000")!!, 0.0)
        assertEquals(4.5, Fmt.parse("4,5")!!, 0.0)
    }
}
