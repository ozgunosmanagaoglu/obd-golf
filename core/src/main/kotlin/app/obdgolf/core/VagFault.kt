package app.obdgolf.core

/** What is wrong, from the low four bits of a VW KWP2000 fault status (VCDS shows them as "008"). */
enum class VagFaultType(val code: Int, val label: Str) {
    TOO_HIGH(1, Str.FT_TOO_HIGH),
    TOO_LOW(2, Str.FT_TOO_LOW),
    MECHANICAL(3, Str.FT_MECHANICAL),
    NO_SIGNAL(4, Str.FT_NO_SIGNAL),
    BASIC_SETTING(5, Str.FT_BASIC_SETTING),
    SHORT_TO_PLUS(6, Str.FT_SHORT_TO_PLUS),
    SHORT_TO_GROUND(7, Str.FT_SHORT_TO_GROUND),
    IMPLAUSIBLE(8, Str.FT_IMPLAUSIBLE),
    OPEN_OR_GROUND(9, Str.FT_OPEN_OR_SHORT),
    OPEN_OR_PLUS(10, Str.FT_OPEN_OR_SHORT),
    OPEN(11, Str.FT_OPEN),
    CIRCUIT(12, Str.FT_CIRCUIT),
    CHECK_OTHERS(13, Str.FT_CHECK_OTHERS),
    DEFECTIVE(14, Str.FT_DEFECTIVE);

    companion object {
        fun of(status: Int): VagFaultType? = entries.firstOrNull { it.code == (status and 0x0F) }
    }
}

/** One entry in a control unit's fault memory. */
data class VagFault(
    /** "P0299" from the engine and gearbox, otherwise the number VW workshop tools show ("00978"). */
    val code: String,
    val isPCode: Boolean,
    /** True: there now. False: happened before, not there at the moment. Null: the unit did not say. */
    val present: Boolean?,
    val type: VagFaultType? = null,
) {
    /** The faulty part in plain words; null when we only know the number. */
    fun describe(strings: Strings): String? =
        if (isPCode) DtcInfo.describe(code, strings.lang) else VagFaults.TEXTS[code]?.let { strings[it] }
}

/** The fault memory of one unit. [faults] is null when the unit is there but its codes could not be read. */
data class UnitFaults(
    val unit: ControlUnit,
    val protocol: UnitInfo.Protocol,
    val faults: List<VagFault>?,
    val raw: String,
) {
    /** How urgent [fault] is, or null when the code alone does not tell. When in doubt we do not guess "can wait". */
    fun severity(fault: VagFault): DtcSeverity? = when {
        fault.isPCode -> DtcSeverity.of(fault.code)
        fault.present != false && unit in SAFETY -> DtcSeverity.SOON
        else -> null
    }

    /** One line for the adapter log; the raw bytes let us check the decoding on a real car. */
    fun logLine(): String = "Unit ${unit.code} ($protocol) faults: " +
        (faults?.joinToString(", ") { f ->
            f.code + (f.type?.let { " type ${it.code}" } ?: "") +
                when (f.present) { true -> " present"; false -> " past"; null -> "" }
        }?.ifEmpty { "none" } ?: "not readable") + ", raw $raw"

    private companion object {
        val SAFETY = setOf(ControlUnit.BRAKES, ControlUnit.AIRBAG, ControlUnit.STEERING)
    }
}

/** Decodes VW fault memory replies. Only read requests; nothing here clears codes. */
object VagFaults {
    /** ReadDTCInformation, codes that failed now or are confirmed. */
    const val UDS_REQUEST = "190209"

    fun udsPending(raw: String): Boolean = DtcParser.messages(raw).let { m -> m.any { it == "7F1978" } && m.none { it.startsWith("5902") } }

    /** "59 02 <mask>" then (3-byte code, status) per fault. Null when nothing answered. */
    fun parseUds(unit: ControlUnit, raw: String): UnitFaults? {
        val messages = DtcParser.messages(raw)
        val msg = messages.firstOrNull { it.startsWith("5902") }
            ?: return messages.firstOrNull { it.startsWith("7F19") }?.let { UnitFaults(unit, UnitInfo.Protocol.UDS, null, it) }
        val body = msg.drop(6)
        val bytes = body.chunked(2).map { it.toIntOrNull(16) }
        val whole = msg.length >= 6 && body.length % 8 == 0 && null !in bytes
        val faults = if (!whole) null else bytes.filterNotNull().chunked(4).mapNotNull { (a, b, c, status) ->
            val number = (a shl 16) or (b shl 8) or c
            if (number == 0) return@mapNotNull null
            val present = status and 0x01 != 0
            // Outside the engine and gearbox the 3 bytes are often a VW number, not a standard code: show it as VW tools do.
            if (unit.usesPCodes) VagFault(DtcParser.decode("%04X".format(number shr 8)), true, present)
            else VagFault(number.toString(), false, present)
        }.distinct()
        return UnitFaults(unit, UnitInfo.Protocol.UDS, faults, msg)
    }

    /** "58 <count>" then (2-byte code, status) per fault. A refusal or a cut-off reply gives null faults, never "no faults". */
    fun parseKwp(unit: ControlUnit, payload: IntArray): UnitFaults {
        val whole = payload.size >= 2 && payload[0] == 0x58 && payload.size >= 2 + payload[1] * 3
        val faults = if (!whole) null else payload.drop(2).take(payload[1] * 3).chunked(3).mapNotNull { (hi, lo, status) ->
            val number = hi * 256 + lo
            if (number == 0) return@mapNotNull null
            // Bits 5-6: 11 stored and there now, 01 stored but not there now.
            val present = when (status shr 5 and 3) { 3 -> true; 1 -> false; else -> null }
            val p = pCode(unit, number)
            VagFault(p ?: "%05d".format(number), p != null, present, VagFaultType.of(status))
        }.distinct()
        return UnitFaults(unit, UnitInfo.Protocol.KWP2000, faults, Tp20.hex(payload))
    }

    private val ControlUnit.usesPCodes get() = this == ControlUnit.ENGINE || this == ControlUnit.GEARBOX

    /** Engine and gearbox: older units add an offset to the P number, newer ones send the code itself. */
    private fun pCode(unit: ControlUnit, number: Int): String? = when {
        !unit.usesPCodes -> null
        number in 16384..17383 -> "P0%03d".format(number - 16384)
        number in 17408..18407 -> "P1%03d".format(number - 17408)
        // Gearboxes also use plain VW numbers such as 01087; no gearbox P code is that low.
        unit == ControlUnit.GEARBOX && number < 0x0500 -> null
        else -> DtcParser.decode("%04X".format(number))
    }

    /** Common VW numbers we have a plain text for. */
    val TEXTS: Map<String, Str> = mapOf(
        "00003" to Str.VF_CONTROL_UNIT,
        "00446" to Str.VF_UNDERVOLTAGE,
        "00526" to Str.VF_BRAKE_LIGHT_SWITCH,
        "00532" to Str.VF_SUPPLY_VOLTAGE,
        "00668" to Str.VF_SUPPLY_VOLTAGE,
        "00716" to Str.VF_RECIRCULATION_FLAP,
        "00978" to Str.VF_LOW_BEAM_LEFT,
        "00979" to Str.VF_LOW_BEAM_RIGHT,
        "00987" to Str.VF_BRAKE_LIGHT_LEFT,
        "01042" to Str.VF_NOT_CODED,
        "01044" to Str.VF_WRONG_CODING,
        "01271" to Str.VF_TEMPERATURE_FLAP,
        "01274" to Str.VF_AIR_FLOW_FLAP,
        "01299" to Str.VF_GATEWAY,
        "01304" to Str.VF_RADIO,
        "01309" to Str.VF_STEERING_UNIT,
        "01314" to Str.VF_ENGINE_UNIT,
        "01316" to Str.VF_ABS_UNIT,
        "01317" to Str.VF_INSTRUMENTS,
        "01493" to Str.VF_TURN_FRONT_LEFT,
        "01495" to Str.VF_HIGH_BEAM_LEFT,
        "01499" to Str.VF_HIGH_BEAM_RIGHT,
        "02394" to Str.VF_PARKING_LIGHT_LEFT,
        "02395" to Str.VF_PARKING_LIGHT_RIGHT,
    )
}
