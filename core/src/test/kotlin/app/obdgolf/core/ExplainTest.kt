package app.obdgolf.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExplainTest {
    @Test fun everyValueHasAnExplanation() {
        Pid.entries.forEach { assertTrue(Explain.covers(it), "no explanation for $it") }
        Metric.all.forEach { Explain.of(it) }   // throws if one is missing
        BrandProfiles.all.flatMap { it.values }.forEach {
            assertTrue(Explain.of(it).info.name.startsWith("INFO_"), "no own text for ${it.id}")
        }
    }

    @Test fun everyExplanationIsTranslated() {
        val keys = Pid.entries.map { Explain.of(it).info } + Explain.battery.info
        for (lang in Lang.entries.filter { it != Lang.EN }) for (k in keys) {
            assertTrue(k in lang.table, "${lang.code} misses $k")
        }
        assertEquals("Normal: 75–105 °C", Strings(Lang.TR).format(Str.NORMAL_RANGE, "75–105 °C"))
    }

    @Test fun coolantIsWarmingWhenColdAndHighWhenHot() {
        val e = Explain.of(Pid.COOLANT_TEMP)
        assertEquals(Status.WARMING, e.status(40.0))
        assertEquals(Status.NORMAL, e.status(90.0))
        assertEquals(Status.HIGH, e.status(112.0))
        assertNull(e.status(null))
    }

    @Test fun lowBatteryIsLowNotWarming() {
        assertEquals(Status.LOW, Explain.battery.status(11.2))
        assertEquals(Status.NORMAL, Explain.battery.status(14.1))
        assertEquals(Status.HIGH, Explain.battery.status(15.6))
    }

    @Test fun valuesWithoutNormalRangeHaveNoStatus() {
        assertNull(Explain.of(Pid.SPEED).status(250.0))
        assertNull(Explain.of(Pid.AMBIENT_TEMP).status(-20.0))
    }

    @Test fun statusMatchesTheDashboardAlarms() {
        // A value the dashboard alarms on must never read "Normal" in the data view.
        for ((metric, limit) in Warnings.above) assertEquals(Status.HIGH, Explain.of(metric).status(limit + 1), "$metric")
        for ((metric, limit) in Warnings.below) assertEquals(Status.LOW, Explain.of(metric).status(limit - 1), "$metric")
    }

    private val data = CarData(
        rpm = 800.0, speedKmh = 0.0, coolantC = 90.0, batteryV = 14.0,
        extra = mapOf(Pid.FUEL_LEVEL to 50.0, Pid.LONG_FUEL_TRIM_1 to 3.1, Pid.OIL_TEMP to 85.0),
    )

    @Test fun simpleViewHidesTechnicalValues() {
        val ids = Explain.sections(data, expert = false).flatMap { s -> s.rows.map { it.id } }
        assertTrue("pid:FUEL_LEVEL" in ids && "pid:OIL_TEMP" in ids)
        assertFalse("pid:LONG_FUEL_TRIM_1" in ids)
        val expert = Explain.sections(data, expert = true).flatMap { s -> s.rows.map { it.id } }
        assertTrue("pid:LONG_FUEL_TRIM_1" in expert)
    }

    @Test fun sectionsFollowTopicOrderAndGroupValues() {
        val sections = Explain.sections(data, expert = false)
        assertEquals(sections.map { it.topic }, sections.map { it.topic }.sortedBy { it.ordinal })
        val temps = sections.first { it.topic == Topic.TEMPS }.rows.map { it.id }
        assertEquals(listOf("coolant", "intake", "ambient", "pid:OIL_TEMP"), temps)
        // Not-yet-read core values stay visible as "—" instead of disappearing.
        assertNull(sections.flatMap { it.rows }.first { it.id == "intake" }.value)
    }

    @Test fun emptyTopicsAreDropped() {
        val topics = Explain.sections(CarData(), expert = false).map { it.topic }
        assertFalse(Topic.EMISSIONS in topics)
    }

    @Test fun everyTopicOffersASimpleDashboardValue() {
        // The dashboard value picker groups by topic and hides technical values by default.
        for (topic in Topic.entries) {
            assertTrue(Metric.all.any { Explain.of(it).let { e -> e.topic == topic && !e.expert } }, "$topic")
        }
    }
}
