package app.obdgolf.core

/**
 * One value from a VW measuring block that the dashboard can show, for older VW group cars
 * (PQ35/PQ46, about 2004–2013, e.g. Golf Mk6) that answer over TP2.0 instead of UDS.
 *
 * Block layouts differ between engines and gearboxes, so a value only counts when the type byte
 * gives [expectUnit] and it lies inside [range]. Anything else shows "—" instead of a wrong number.
 */
class BlockValue(
    /** Stable id, saved in the dashboard layout. */
    val id: String,
    val label: Str,
    val unit: VagUnit,
    val group: Int,
    /** 0-based field in the block (VCDS counts from 1). */
    val index: Int,
    val expectUnit: String,
    val range: ClosedFloatingPointRange<Double>,
    /** Default dashboard warning, metric; null for none. */
    val warnAbove: Double? = null,
) {
    fun pick(block: MeasuringBlock): Double? {
        if (block.unit != unit.address || block.group != group) return null
        val v = block.values.getOrNull(index) ?: return null
        if (v.unit != expectUnit) return null
        return v.value?.takeIf { it in range }
    }

    override fun toString() = id
}

object BlockValues {
    /** Engine oil temperature: engine group 134, field 1 (Bosch MED17/EDC17 engines, e.g. 1.4 TSI, 2.0 TDI CR). */
    val OIL_TEMP = BlockValue("pq.oil_temp", Str.BRAND_OIL_TEMP, VagUnit.ENGINE, 134, 0, "°C", -40.0..180.0, warnAbove = 130.0)

    /** DSG oil temperature: gearbox group 11, field 1 (DQ200 7-speed and DQ250 6-speed). */
    val GEARBOX_TEMP = BlockValue("pq.gearbox_temp", Str.BRAND_GEARBOX_TEMP, VagUnit.GEARBOX, 11, 0, "°C", -40.0..160.0, warnAbove = 120.0)

    val all = listOf(OIL_TEMP, GEARBOX_TEMP)

    fun byId(id: String): BlockValue? = all.firstOrNull { it.id == id }
}
