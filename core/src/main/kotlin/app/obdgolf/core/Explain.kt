package app.obdgolf.core

/**
 * The plain-language layer on top of the raw values: which topic a value belongs to, a one-line
 * "what does this mean" text, a normal range and whether it is technical enough to hide unless
 * the user turns on expert mode. Screens use this so they never have to show jargon unexplained.
 */
enum class Topic(val label: Str) {
    DRIVING(Str.TOPIC_DRIVING),
    ENGINE(Str.TOPIC_ENGINE),
    TEMPS(Str.TOPIC_TEMPS),
    FUEL(Str.TOPIC_FUEL),
    ELECTRIC(Str.TOPIC_ELECTRIC),
    EMISSIONS(Str.TOPIC_EMISSIONS),
}

/** A value judged against its normal range. Colour in the UI always comes with this word. */
enum class Status(val label: Str) {
    NORMAL(Str.STATUS_NORMAL),
    LOW(Str.STATUS_LOW),
    HIGH(Str.STATUS_HIGH),
    /** Below normal, but only because the engine is still cold: not a problem. */
    WARMING(Str.STATUS_WARMING),
}

class Explainer(
    val topic: Topic,
    val info: Str,
    /** Technical value: hidden in the simple view, shown in expert mode. */
    val expert: Boolean = false,
    /** Metric. Null when there is no "normal" (speed, outside temperature…). */
    val normal: ClosedFloatingPointRange<Double>? = null,
    /** Below [normal] reads as "warming up" rather than "low" (engine temperatures). */
    val coldMeansWarming: Boolean = false,
) {
    fun status(value: Double?): Status? {
        val range = normal ?: return null
        val v = value ?: return null
        return when {
            v < range.start -> if (coldMeansWarming) Status.WARMING else Status.LOW
            v > range.endInclusive -> Status.HIGH
            else -> Status.NORMAL
        }
    }
}

/** One line of the simple data view. [unit] is metric; the UI converts it like any other value. */
data class InfoRow(
    val id: String,
    val label: Str,
    val value: Double?,
    val unit: String,
    val decimals: Int,
    val explainer: Explainer,
) {
    val status: Status? get() = explainer.status(value)
}

data class InfoSection(val topic: Topic, val rows: List<InfoRow>)

object Explain {
    private fun e(topic: Topic, pid: Pid, expert: Boolean = false, normal: ClosedFloatingPointRange<Double>? = null, warming: Boolean = false) =
        pid to Explainer(topic, Str.valueOf("INFO_${pid.name}"), expert, normal, warming)

    private val byPid: Map<Pid, Explainer> = mapOf(
        e(Topic.DRIVING, Pid.SPEED),
        e(Topic.DRIVING, Pid.THROTTLE),
        e(Topic.DRIVING, Pid.RELATIVE_THROTTLE, expert = true),
        e(Topic.DRIVING, Pid.ACCEL_PEDAL_D, expert = true),
        e(Topic.DRIVING, Pid.ACCEL_PEDAL_E, expert = true),
        e(Topic.DRIVING, Pid.THROTTLE_ACTUATOR, expert = true),

        e(Topic.ENGINE, Pid.RPM, normal = 0.0..(Warnings.above[Metric.Core.RPM] ?: 6200.0)),
        e(Topic.ENGINE, Pid.ENGINE_LOAD),
        e(Topic.ENGINE, Pid.RUN_TIME),
        e(Topic.ENGINE, Pid.MAP, expert = true),
        e(Topic.ENGINE, Pid.MAF, expert = true),
        e(Topic.ENGINE, Pid.TIMING_ADVANCE, expert = true),
        e(Topic.ENGINE, Pid.ABSOLUTE_LOAD, expert = true),
        e(Topic.ENGINE, Pid.DEMANDED_TORQUE, expert = true),
        e(Topic.ENGINE, Pid.ACTUAL_TORQUE, expert = true),
        e(Topic.ENGINE, Pid.BARO, expert = true),

        e(Topic.TEMPS, Pid.COOLANT_TEMP, normal = 75.0..(Warnings.above[Metric.Core.COOLANT] ?: 105.0), warming = true),
        e(Topic.TEMPS, Pid.OIL_TEMP, normal = 70.0..(Warnings.above[Metric.Extra(Pid.OIL_TEMP)] ?: 130.0), warming = true),
        e(Topic.TEMPS, Pid.AMBIENT_TEMP),
        e(Topic.TEMPS, Pid.INTAKE_TEMP),

        e(Topic.FUEL, Pid.FUEL_LEVEL, normal = (Warnings.below[Metric.Extra(Pid.FUEL_LEVEL)] ?: 10.0)..100.0),
        e(Topic.FUEL, Pid.FUEL_RATE),
        e(Topic.FUEL, Pid.SHORT_FUEL_TRIM_1, expert = true, normal = -10.0..10.0),
        e(Topic.FUEL, Pid.LONG_FUEL_TRIM_1, expert = true, normal = -10.0..10.0),
        e(Topic.FUEL, Pid.SHORT_FUEL_TRIM_2, expert = true, normal = -10.0..10.0),
        e(Topic.FUEL, Pid.LONG_FUEL_TRIM_2, expert = true, normal = -10.0..10.0),
        e(Topic.FUEL, Pid.FUEL_PRESSURE, expert = true),
        e(Topic.FUEL, Pid.FUEL_RAIL_PRESSURE, expert = true),
        e(Topic.FUEL, Pid.LAMBDA, expert = true),
        e(Topic.FUEL, Pid.ETHANOL, expert = true),

        e(Topic.ELECTRIC, Pid.MODULE_VOLTAGE, expert = true, normal = BATTERY_NORMAL),

        e(Topic.EMISSIONS, Pid.DISTANCE_WITH_MIL),
        e(Topic.EMISSIONS, Pid.DISTANCE_SINCE_CLEAR),
        e(Topic.EMISSIONS, Pid.CATALYST_TEMP_1, expert = true, normal = 0.0..(Warnings.above[Metric.Extra(Pid.CATALYST_TEMP_1)] ?: 850.0)),
        e(Topic.EMISSIONS, Pid.COMMANDED_EGR, expert = true),
    )

    /** Battery voltage comes from the adapter (ATRV), not from a PID. */
    val battery = Explainer(Topic.ELECTRIC, Str.INFO_BATTERY, normal = BATTERY_NORMAL)

    private val byBrand: Map<String, Explainer> = mapOf(
        "vag.oil_temp" to Explainer(Topic.TEMPS, Str.INFO_BRAND_OIL_TEMP, normal = 70.0..130.0, coldMeansWarming = true),
        "vag.gearbox_temp" to Explainer(Topic.TEMPS, Str.INFO_BRAND_GEARBOX_TEMP, normal = 30.0..110.0, coldMeansWarming = true),
    )

    /** Brand values we have no text for yet fall back to this. */
    private val brandFallback = Explainer(Topic.ENGINE, Str.BRAND_DATA_HINT, expert = true)

    fun of(pid: Pid): Explainer = byPid.getValue(pid)
    fun of(value: BrandValue): Explainer = byBrand[value.id] ?: brandFallback
    fun of(metric: Metric): Explainer = when (metric) {
        Metric.Core.BATTERY -> battery
        is Metric.Core -> of(metric.pid)
        is Metric.Extra -> of(metric.pid)
        Metric.Boost -> boost
        is Metric.Brand -> of(metric.value)
        // Same value as the UDS one on newer cars, read from a measuring block instead.
        is Metric.Block -> byBrand[metric.value.id.replace("pq.", "vag.")] ?: brandFallback
    }

    /** Boost is computed from manifold and outside pressure; normal up to about 1.5 bar over outside. */
    val boost = Explainer(Topic.ENGINE, Str.INFO_BOOST, expert = true)

    /** True for every PID, so a new PID without an explanation fails the unit test, not the user. */
    fun covers(pid: Pid): Boolean = pid in byPid

    /** The PID behind a core value (all but battery). */
    private val Metric.Core.pid: Pid
        get() = when (this) {
            Metric.Core.RPM -> Pid.RPM
            Metric.Core.SPEED -> Pid.SPEED
            Metric.Core.COOLANT -> Pid.COOLANT_TEMP
            Metric.Core.INTAKE -> Pid.INTAKE_TEMP
            Metric.Core.AMBIENT -> Pid.AMBIENT_TEMP
            Metric.Core.LOAD -> Pid.ENGINE_LOAD
            Metric.Core.THROTTLE -> Pid.THROTTLE
            Metric.Core.BATTERY -> error("battery has no PID")
        }

    /**
     * Everything in [d], grouped by topic in a fixed order. The simple view ([expert] false) leaves out
     * technical values. Core values are always listed (as "—" until read); extras and brand values only
     * when the car answered them. Empty topics are dropped.
     */
    fun sections(d: CarData, expert: Boolean): List<InfoSection> {
        val rows = buildList {
            Metric.Core.entries.forEach { m ->
                add(InfoRow(m.id, m.label, m.read(d), m.unit, m.decimals, of(m)))
            }
            d.extra.entries.sortedBy { it.key.number }.forEach { (pid, v) ->
                add(InfoRow("pid:${pid.name}", pid.labelKey, v, pid.unit, pid.decimals, of(pid)))
            }
            d.brand.forEach { (b, v) -> add(InfoRow(b.id, b.label, v, b.unit, b.decimals, of(b))) }
        }
        return Topic.entries.mapNotNull { topic ->
            rows.filter { it.explainer.topic == topic && (expert || !it.explainer.expert) }
                .takeIf { it.isNotEmpty() }
                ?.let { InfoSection(topic, it) }
        }
    }
}

/** Matches the low-battery alarm; above 15 V the charging system over-charges. */
private val BATTERY_NORMAL = (Warnings.below[Metric.Core.BATTERY] ?: 11.8)..15.0
