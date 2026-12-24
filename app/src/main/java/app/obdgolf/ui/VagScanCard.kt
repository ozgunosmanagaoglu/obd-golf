package app.obdgolf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.obdgolf.VagScanState
import app.obdgolf.core.Str
import app.obdgolf.core.UnitFaults
import app.obdgolf.core.VagFault

/** VW group cars: the fault memory of every control unit, not only the engine. Read only. */
@Composable
fun VagScanCard(state: VagScanState, enabled: Boolean, onScan: () -> Unit) {
    val reading = state as? VagScanState.Reading
    val found = when (state) {
        is VagScanState.Reading -> state.found
        is VagScanState.Done -> state.found
        else -> emptyList()
    }
    SectionLabel(s(Str.VS_TITLE))
    Text(s(Str.VS_HINT), color = C.Muted, fontSize = 13.sp, lineHeight = 18.sp)
    OutlinedButton(
        onClick = onScan, enabled = enabled && reading == null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text(s(Str.VS_BUTTON), color = if (enabled && reading == null) C.Text else C.Dim, fontWeight = FontWeight.SemiBold) }

    if (reading != null) {
        Text(s(Str.VS_READING, s(reading.current.label), reading.index + 1, reading.total), color = C.Muted, fontSize = 14.sp)
        LinearProgressIndicator(
            progress = { reading.index / reading.total.toFloat() },
            modifier = Modifier.fillMaxWidth(), color = C.Red, trackColor = C.Track,
        )
    }
    if (state is VagScanState.Error) Text(s(state.message), color = C.Amber, fontSize = 14.sp)
    if (state is VagScanState.Done) {
        if (found.isEmpty()) Text(s(Str.CU_NONE), color = C.Amber, fontSize = 14.sp)
        else Text(
            s(Str.VS_SUMMARY, found.size, found.sumOf { it.faults?.size ?: 0 }),
            color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        )
    }
    if (found.isNotEmpty()) Card {
        // Units with faults first: they are what the user came to see.
        found.sortedBy { u -> if (u.faults == null) 1 else if (u.faults!!.isEmpty()) 2 else 0 }.forEachIndexed { i, u ->
            if (i > 0) HorizontalDivider(color = C.Divider)
            UnitFaultsRow(u)
        }
    }
    if (state is VagScanState.Done && found.isNotEmpty()) {
        Text(s(Str.VS_FOOTER, s(Str.CLEAR_CODES)), color = C.Dim, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun UnitFaultsRow(u: UnitFaults) = Column(
    Modifier.fillMaxWidth().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    val faults = u.faults
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(s(u.unit.label), color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (faults != null && faults.isEmpty()) Chip(s(Str.VS_NO_FAULTS), C.Green)
    }
    if (faults == null) Text(s(Str.VS_REFUSED), color = C.Muted, fontSize = 13.sp, lineHeight = 18.sp)
    faults?.forEach { FaultRow(u, it) }
}

@Composable
private fun FaultRow(u: UnitFaults, f: VagFault) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(f.code, color = C.Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        when (f.present) {
            true -> Chip(s(Str.VS_PRESENT), C.Amber)
            false -> Chip(s(Str.VS_PAST), C.Muted)
            null -> {}
        }
    }
    Text(f.describe(LocalStrings.current) ?: s(Str.VS_UNKNOWN_CODE), color = C.Text, fontSize = 15.sp)
    f.type?.let { Text(s(it.label), color = C.Muted, fontSize = 13.sp) }
    u.severity(f)?.let { sev ->
        SeverityChip(sev)
        Text(s(sev.advice), color = C.Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun Chip(text: String, color: Color) = Text(
    text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 4.dp),
)
