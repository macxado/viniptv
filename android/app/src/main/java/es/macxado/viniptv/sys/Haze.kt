package es.macxado.viniptv.sys

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.rememberHazeState

/* El desenfoque de las piezas flotantes. Cada sistema usa una versión distinta de Haze, con otros nombres. */

@Composable fun hazeState(on: Boolean): HazeState = rememberHazeState(blurEnabled = on)
/** Desenfoca lo de detrás y lo tiñe de [tint]; sin desenfoque, solo [flat]. */
@Composable fun Modifier.frosted(s: HazeState, back: Color, tint: Color, r: Dp, flat: Color) = hazeEffect(s, HazeStyle(back, listOf(HazeTint(tint)), r, .04f, HazeTint(flat)))
