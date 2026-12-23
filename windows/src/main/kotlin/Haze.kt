package es.macxado.viniptv.sys

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState

/* En Windows no hay desenfoque: esta versión de Haze no va con la suya de Compose y cierra la app. */

@Composable fun hazeState(on: Boolean): HazeState = rememberHazeState(blurEnabled = false)
@Composable fun Modifier.frosted(s: HazeState, back: Color, tint: Color, r: Dp, flat: Color) = background(flat)
