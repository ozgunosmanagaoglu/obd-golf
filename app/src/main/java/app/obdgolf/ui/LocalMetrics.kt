package app.obdgolf.ui

import androidx.compose.runtime.staticCompositionLocalOf
import app.obdgolf.core.Metric

/** Values the tile picker offers: generic ones, plus VW values when the connected car has them. */
val LocalMetrics = staticCompositionLocalOf { Metric.all }
