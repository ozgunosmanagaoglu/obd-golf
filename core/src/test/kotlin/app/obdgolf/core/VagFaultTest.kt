package app.obdgolf.core

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A Golf Mk6-like car whose units keep their fault memory on TP2.0, at the logical addresses in [units]. */
private class Mk6Faults(units: Set<Int>, busy: Boolean = false, faults: (Int) -> IntArray?) : ElmIo {
    val sim = Tp20Sim(units, { _, _ -> null }, faults = faults, busyFirst = busy)
    val sent = mutableListOf<String>()

    override suspend fun exchange(command: String, timeoutMs: Long): String {
        sent += command
        sim.exchange(command)?.let { return it }
        return when (command) {
            "ATZ" -> "ELM327 v1.5\r"
            "0100" -> "4100BE3FA813\r"
            "ATDPN" -> "A6\r"
            "0902" -> "014\r0:490201575657\r1:5A5A5A314B5A42\r2:50303030303030\r"
            else -> if (command.startsWith("AT")) "OK\r" else "NO DATA\r"
        }
    }

    override fun close() {}
}

class VagFaultTest {
    private fun kwp(unit: ControlUnit, vararg bytes: Int) = VagFaults.parseKwp(unit, bytes)

    /** Codes and status bytes as VCDS prints them for real cars. */
    @Test fun kwpCodesAndStatus() {
        val f = assertNotNull(kwp(ControlUnit.CENTRAL_ELECTRICS, 0x58, 3, 0x03, 0xD2, 0x77, 0x03, 0xD3, 0x37, 0x03, 0xDB, 0x6C).faults)
        assertEquals(listOf("00978", "00979", "00987"), f.map { it.code })
        assertEquals(listOf<Boolean?>(true, false, true), f.map { it.present })
        assertEquals(listOf<VagFaultType?>(VagFaultType.SHORT_TO_GROUND, VagFaultType.SHORT_TO_GROUND, VagFaultType.CIRCUIT), f.map { it.type })
    }

    @Test fun warningLampBitDoesNotChangeTheRest() {
        val f = kwp(ControlUnit.STEERING, 0x58, 1, 0x04, 0x12, 0xE4).faults!!.single()
        assertEquals(true, f.present)
        assertEquals(VagFaultType.NO_SIGNAL, f.type)
    }

    @Test fun enginePCodes() {
        fun code(unit: ControlUnit, n: Int) = kwp(unit, 0x58, 1, n shr 8, n and 0xFF, 0x60).faults!!.single().code
        assertEquals("P0562", code(ControlUnit.ENGINE, 1378))
        assertEquals("P2293", code(ControlUnit.ENGINE, 8851))
        assertEquals("P0010", code(ControlUnit.ENGINE, 16394)) // older units: offset 16384
        assertEquals("P1100", code(ControlUnit.ENGINE, 17508)) // offset 17408
        assertEquals("01087", code(ControlUnit.GEARBOX, 1087))
        assertEquals("P0741", code(ControlUnit.GEARBOX, 0x0741))
    }

    @Test fun emptyMemoryIsNoFaults() = assertEquals(emptyList(), kwp(ControlUnit.BRAKES, 0x58, 0).faults)

    /** A refusal or a cut-off reply must never look like "no faults". */
    @Test fun refusedOrCutOffIsNotReadable() {
        assertNull(kwp(ControlUnit.BRAKES, 0x7F, 0x18, 0x11).faults)
        assertNull(kwp(ControlUnit.BRAKES, 0x58, 2, 0x05, 0x24, 0x64).faults)
        assertNull(kwp(ControlUnit.BRAKES).faults)
        assertNull(VagFaults.parseUds(ControlUnit.AIRBAG, "7F1911\r")!!.faults)
        assertNull(VagFaults.parseUds(ControlUnit.AIRBAG, "5902FFD011\r")!!.faults)
        assertNull(VagFaults.parseUds(ControlUnit.AIRBAG, "NO DATA\r"))
    }

    @Test fun udsMultiFrame() {
        val r = assertNotNull(VagFaults.parseUds(ControlUnit.INSTRUMENTS, "00B\r0:5902FFD01100\r1:08C140000900AA\r"))
        assertEquals(listOf("13635840", "12664832"), r.faults!!.map { it.code })
        assertEquals(listOf<Boolean?>(false, true), r.faults!!.map { it.present })
    }

    @Test fun udsEngineIsPCode() =
        assertEquals(VagFault("P0299", true, true), VagFaults.parseUds(ControlUnit.ENGINE, "5902FF02990009\r")!!.faults!!.single())

    @Test fun severityNeverGuessesCanWait() {
        val brakes = kwp(ControlUnit.BRAKES, 0x58, 2, 0x05, 0x22, 0x64, 0x05, 0x22, 0x24)
        assertEquals(listOf(DtcSeverity.SOON, null), brakes.faults!!.map(brakes::severity))
        val lights = kwp(ControlUnit.CENTRAL_ELECTRICS, 0x58, 1, 0x03, 0xD2, 0x6C)
        assertNull(lights.severity(lights.faults!!.single()))
    }

    /** On a Mk6 TP2.0 address 09 is the power steering, not central electrics (which is 20). */
    @Test fun usesLogicalAddressesNotWorkshopNumbers() = runBlocking {
        val io = Mk6Faults(setOf(0x09, 0x20)) { unit -> if (unit == 0x20) intArrayOf(0x03, 0xD2, 0x6C) else intArrayOf() }
        val s = ObdSession(io).also { it.initialize() }
        assertEquals("00978", s.readUnitFaults(ControlUnit.CENTRAL_ELECTRICS)!!.faults!!.single().code)
        assertEquals(emptyList(), s.readUnitFaults(ControlUnit.STEERING)!!.faults)
        assertNull(s.readUnitFaults(ControlUnit.BRAKES))
        assertFalse(io.sim.raw)
        assertEquals("7E0", io.sim.header)
    }

    /** More than one frame block, so our acknowledgements matter. */
    @Test fun longFaultListOverTp20() = runBlocking {
        val io = Mk6Faults(setOf(0x03)) { IntArray(60) { i -> if (i % 3 == 2) 0x64 else i + 1 } }
        val s = ObdSession(io).also { it.initialize() }
        assertEquals(20, s.readUnitFaults(ControlUnit.BRAKES)!!.faults!!.size)
    }

    @Test fun waitsForABusyUnit() = runBlocking {
        val io = Mk6Faults(setOf(0x03), busy = true) { intArrayOf(0x05, 0x22, 0x64) }
        val s = ObdSession(io).also { it.initialize() }
        assertEquals("01314", s.readUnitFaults(ControlUnit.BRAKES)!!.faults!!.single().code)
    }

    /** The scan only reads: no clear (14, 04), write (2E, 3B) or reset (11) request reaches any unit. */
    @Test fun scanSendsOnlyReadRequests() = runBlocking {
        val io = Mk6Faults(ControlUnit.entries.mapNotNull { it.tpAddress }.toSet()) { intArrayOf() }
        val s = ObdSession(io).also { it.initialize() }
        io.sent.clear()
        for (u in ControlUnit.entries) s.readUnitFaults(u)
        // TP2.0 data frames: opcode 1x, two length bytes, then the KWP service.
        val kwp = io.sent.filter { it.matches(Regex("1[0-9A-F]000[0-9A-F]{3}.*")) }.map { it.substring(6, 8) }.toSet()
        assertEquals(setOf("10", "18"), kwp)
        val other = io.sent.filter { !it.startsWith("AT") && it.length == 6 && it.startsWith("19") }.toSet()
        assertEquals(setOf(VagFaults.UDS_REQUEST), other)
        assertTrue(io.sent.none { it == "04" || it.startsWith("14") || it.startsWith("2E") })
    }

    @Test fun demoScanFindsTheFaultsAndLiveValuesGoOn(): Unit = runBlocking {
        val s = ObdSession(DemoElmIo()).also { it.initialize() }
        val all = ControlUnit.entries.mapNotNull { s.readUnitFaults(it) }
        assertEquals(listOf("P0299", "P0301", "00978", "01304"), all.flatMap { it.faults!! }.map { it.code })
        assertEquals("Kısa far, sol", all.flatMap { it.faults!! }[2].describe(Strings(Lang.TR)))
        assertNotNull(s.poll().first().rpm)
    }

    @Test fun logLineKeepsRawBytes() = assertEquals(
        "Unit 09 (KWP2000) faults: 00978 type 12 present, raw 580103D26C",
        kwp(ControlUnit.CENTRAL_ELECTRICS, 0x58, 1, 0x03, 0xD2, 0x6C).logLine(),
    )
}
