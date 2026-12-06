package app.obdgolf.core

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Faz 5.5: boost, VW oil and DSG temperatures as dashboard tiles. */
class VwGaugesTest {
    private fun block(unit: Int, group: Int, vararg triples: Int) =
        MeasuringBlocks.parse(unit, group, intArrayOf(0x61, group) + triples)!!

    // Boost = manifold pressure − outside air pressure.
    @Test fun boostUsesBaro() =
        assertEquals(60.0, Metric.Boost.read(CarData(extra = mapOf(Pid.MAP to 157.0, Pid.BARO to 97.0))))

    @Test fun boostFallsBackToSeaLevel() =
        assertEquals(157.0 - Metric.Boost.SEA_LEVEL_KPA, Metric.Boost.read(CarData(extra = mapOf(Pid.MAP to 157.0)))!!, 1e-9)

    @Test fun vacuumIsNegative() = assertTrue(Metric.Boost.read(CarData(extra = mapOf(Pid.MAP to 30.0, Pid.BARO to 100.0)))!! < 0)
    @Test fun noMapNoBoost() = assertNull(Metric.Boost.read(CarData(extra = mapOf(Pid.BARO to 100.0))))

    // A block value only counts with the expected unit, position and range.
    @Test fun dsgTempFromGroup11() =
        assertEquals(74.0, BlockValues.GEARBOX_TEMP.pick(block(0x02, 11, 0x1A, 0x00, 74, 0x08, 0x0A, 0x00)))

    @Test fun oilTempFromGroup134() =
        assertEquals(92.0, BlockValues.OIL_TEMP.pick(block(0x01, 134, 0x05, 0x0A, 192)))

    @Test fun wrongUnitIsHidden() = assertNull(BlockValues.GEARBOX_TEMP.pick(block(0x02, 11, 0x01, 0xC8, 20)))
    @Test fun otherGroupIsHidden() = assertNull(BlockValues.GEARBOX_TEMP.pick(block(0x02, 12, 0x1A, 0x00, 74)))
    @Test fun outOfRangeIsHidden() = assertNull(BlockValues.OIL_TEMP.pick(block(0x01, 134, 0x05, 0xFF, 255)))
    @Test fun shortBlockIsHidden() = assertNull(BlockValues.OIL_TEMP.pick(block(0x01, 134)))

    @Test fun idsRoundTrip() {
        for (m in Metric.all + Metric.makerSpecific) assertEquals(m, Metric.byId(m.id), m.id)
        assertNull(Metric.byId("block:nope"))
        assertNull(Metric.byId("brand:nope"))
    }

    @Test fun everyTileHasAnExplanation() {
        assertEquals(Str.INFO_BOOST, Explain.of(Metric.Boost).info)
        assertEquals(Str.INFO_BRAND_GEARBOX_TEMP, Explain.of(Metric.Block(BlockValues.GEARBOX_TEMP)).info)
        assertEquals(Str.INFO_BRAND_OIL_TEMP, Explain.of(Metric.Block(BlockValues.OIL_TEMP)).info)
        for (m in Metric.all + Metric.makerSpecific) Explain.of(m)
    }

    @Test fun savedLayoutKeepsVwTiles() {
        val d = Dashboard(Preset.MINIMAL, listOf(DashboardPage(listOf(Gauge(Metric.Boost), Gauge(Metric.Block(BlockValues.GEARBOX_TEMP))))))
        assertEquals(d, DashboardCodec.decode(DashboardCodec.encode(d)))
    }

    @Test fun pickerOffersOnlyWhatTheCarHas() {
        val generic = Metric.available(emptyList(), blocks = false)
        assertTrue(Metric.Boost in generic)
        assertTrue(generic.none { it is Metric.Brand || it is Metric.Block })
        val pq = Metric.available(emptyList(), blocks = true)
        assertTrue(Metric.Block(BlockValues.GEARBOX_TEMP) in pq)
        val mqb = Metric.available(BrandProfiles.VAG.values, blocks = false)
        assertTrue(mqb.any { it is Metric.Brand } && mqb.none { it is Metric.Block })
    }

    @Test fun dsgTileWarnsWhenHot() {
        val g = Gauge(Metric.Block(BlockValues.GEARBOX_TEMP))
        assertNull(g.alarm(CarData(blocks = mapOf(BlockValues.GEARBOX_TEMP to 95.0))))
        assertNotNull(g.alarm(CarData(blocks = mapOf(BlockValues.GEARBOX_TEMP to 125.0))))
    }

    // End to end with the demo car: the dashboard's VW tiles fill in while polling.
    @Test fun demoPollsWatchedValues(): Unit = runBlocking {
        val s = ObdSession(DemoElmIo()).also { it.initialize() }
        assertTrue(s.supportsMeasuringBlocks)
        s.watched = setOf(Metric.Boost, Metric.Block(BlockValues.GEARBOX_TEMP), Metric.Block(BlockValues.OIL_TEMP))
        val d = s.poll().first()
        assertNotNull(Metric.Boost.read(d))
        assertNotNull(d.blocks[BlockValues.GEARBOX_TEMP])
        assertNotNull(d.blocks[BlockValues.OIL_TEMP])
    }

    @Test fun nothingWatchedNoBlockReads(): Unit = runBlocking {
        val s = ObdSession(DemoElmIo()).also { it.initialize() }
        val d = s.poll().take(2).toList().last()
        assertTrue(d.blocks.isEmpty())
    }
}
