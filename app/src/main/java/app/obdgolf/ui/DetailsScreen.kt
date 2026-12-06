package app.obdgolf.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.obdgolf.BlockState
import app.obdgolf.UnitsState
import app.obdgolf.core.AdapterCheck
import app.obdgolf.core.CarData
import app.obdgolf.core.Explain
import app.obdgolf.core.Explainer
import app.obdgolf.core.InfoRow
import app.obdgolf.core.Status
import app.obdgolf.core.Str
import app.obdgolf.core.VagUnit
import app.obdgolf.core.VehicleInfo

/**
 * The "Data" tab in plain language: values grouped by topic (driving, engine, temperatures…), each with a
 * status word against its normal range. Tapping a row opens a one-line explanation and the normal range.
 * Technical values (fuel trims, sensor signals, control units) appear only in expert mode.
 */
@Composable
fun DetailsScreen(
    d: CarData,
    vehicle: VehicleInfo?,
    adapterLabel: String?,
    measuring: Boolean = false,
    block: BlockState = BlockState.Idle,
    onReadBlock: (VagUnit, Int) -> Unit = { _, _ -> },
    controlUnits: UnitsState = UnitsState.Idle,
    onReadUnits: () -> Unit = {},
    adapterCheck: AdapterCheck? = null,
    expert: Boolean = false,
    onExpert: (Boolean) -> Unit = {},
    /** Row id opened at start; for screenshots. */
    initiallyOpen: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(s(Str.ALL_DATA), color = C.Text, style = Type.headline, modifier = Modifier.weight(1f))
            val live = d.refreshHz != null
            StatusDot(if (live) C.Green else C.Dim)
            Text(
                when {
                    !live -> s(Str.WAITING)
                    expert -> s(Str.LIVE_HZ, d.refreshHz.fmt(1))
                    else -> s(Str.LIVE)
                },
                color = C.Muted, style = Type.caption, modifier = Modifier.padding(start = Space.s),
            )
        }

        ExpertToggle(expert, onExpert)
        adapterCheck?.let { AdapterCheckCard(it) }

        Explain.sections(d, expert).forEach { section ->
            SectionLabel(s(section.topic.label), Modifier.padding(top = Space.s))
            Card {
                section.rows.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(color = C.Divider)
                    InfoValueRow(row, open == row.id) { open = if (open == row.id) null else row.id }
                }
            }
        }

        if (vehicle != null || adapterLabel != null) {
            SectionLabel(s(Str.VEHICLE), Modifier.padding(top = Space.s))
            Card {
                val rows = listOfNotNull(
                    vehicle?.let { s(Str.VEHICLE) to (it.label ?: s(Str.UNKNOWN_VEHICLE)) },
                    vehicle?.takeIf { expert }?.let { "VIN" to it.vin },
                    adapterLabel?.takeIf { expert }?.let { s(Str.ADAPTER) to it },
                )
                rows.forEachIndexed { i, (l, v) ->
                    if (i > 0) HorizontalDivider(color = C.Divider)
                    RowItem(l, v)
                }
            }
        }
        if (expert && measuring) {
            MeasuringBlockCard(block, onReadBlock)
            ControlUnitsCard(controlUnits, onReadUnits)
        }
    }
}

@Composable
private fun ExpertToggle(on: Boolean, onChange: (Boolean) -> Unit) = Card {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch.min).clickable { onChange(!on) }
            .padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Space.m)) {
            Text(s(Str.EXPERT_MODE), color = C.Text, style = Type.body)
            Text(s(Str.EXPERT_MODE_HINT), color = C.Muted, style = Type.caption)
        }
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.Red))
    }
}

/** Colour of a status. Never shown alone: the word always goes with it. */
internal fun Status.color(): Color = when (this) {
    Status.NORMAL -> C.Green
    Status.WARMING -> C.Muted
    Status.LOW -> C.Amber
    Status.HIGH -> C.Alarm
}

@Composable
internal fun StatusTag(status: Status, modifier: Modifier = Modifier) = Row(
    modifier.clip(RoundedCornerShape(Radius.chip)).background(C.Raised).padding(horizontal = Space.s, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    StatusDot(status.color())
    Text(s(status.label), color = C.Text, style = Type.caption)
}

@Composable
private fun InfoValueRow(row: InfoRow, open: Boolean, onToggle: () -> Unit) {
    val units = LocalUnits.current
    val unit = units.convert(0.0, row.unit).second
    val value = row.value?.let { units.convert(it, row.unit).first }.fmt(units.decimalsFor(row.unit, row.decimals))
    val label = s(row.label)
    val status = row.status
    val statusText = status?.let { s(it.label) }
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).heightIn(min = 56.dp)
            .padding(horizontal = Space.l, vertical = Space.m)
            .semantics { contentDescription = listOfNotNull(label, "$value $unit", statusText).joinToString(", ") },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(label, color = C.Text, style = Type.body)
                status?.let { StatusTag(it) }
            }
            Text(value, color = if (row.value == null) C.Dim else C.Text, style = Type.title)
            if (row.value != null && unit.isNotEmpty()) {
                Text(" $unit", color = C.Muted, style = Type.label)
            }
            Icon(
                if (open) Icons.Filled.KeyboardArrowUp else Icons.Outlined.Info,
                contentDescription = null,
                tint = C.Dim,
                modifier = Modifier.padding(start = Space.s).size(18.dp),
            )
        }
        AnimatedVisibility(open) {
            ExplainText(row.explainer, row.unit, row.decimals, Modifier.padding(top = Space.s))
        }
    }
}

/** The explanation of a value and its normal range in the user's units. Shared by the Data tab and the dashboard. */
@Composable
internal fun ExplainText(explainer: Explainer, metricUnit: String, decimals: Int, modifier: Modifier = Modifier) {
    val units = LocalUnits.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(s(explainer.info), color = C.Muted, style = Type.body)
        explainer.normal?.let { r ->
            val dec = units.decimalsFor(metricUnit, decimals)
            val unit = units.convert(0.0, metricUnit).second
            val lo = units.convert(r.start, metricUnit).first.fmt(dec)
            val hi = units.convert(r.endInclusive, metricUnit).first.fmt(dec)
            Text(s(Str.NORMAL_RANGE, "$lo–$hi $unit".trim()), color = C.Text, style = Type.caption)
        }
    }
}
