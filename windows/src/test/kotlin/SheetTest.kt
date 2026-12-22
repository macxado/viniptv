package es.macxado.viniptv

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.data.Settings
import es.macxado.viniptv.sys.SheetHost
import es.macxado.viniptv.ui.ViniTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Con un panel abierto, el teclado solo actúa en él. */
@OptIn(ExperimentalTestApi::class) class SheetTest {
    @get:Rule val rule = createComposeRule()
    @Test fun teclado() {
        val did = mutableListOf<String>(); var sheet by mutableStateOf<Sheet?>(null); val film = FocusRequester()
        rule.setContent { ViniTheme(Settings()) { Box(Modifier.size(900.dp)) {
            Column { Text("Película", Modifier.focusRequester(film).clickable { did += "película" }); Text("Otra", Modifier.clickable { did += "otra" }) }
            SheetHost(sheet) { sheet = null } } } }
        rule.runOnIdle { film.requestFocus() }; val root = rule.onRoot()
        root.performKeyInput { pressKey(Key.Enter) }; rule.runOnIdle { assertEquals(listOf("película"), did); did.clear(); sheet = Sheet("¿Eliminar?", listOf(Option("Eliminar") { did += "eliminar" }, Option("Cancelar") { did += "cancelar" })) }
        root.performKeyInput { pressKey(Key.Enter) }; rule.runOnIdle { assertEquals("Intro nada más abrir no hace nada", emptyList<String>(), did) }
        // Se recorre de sobra en los dos sentidos: el foco nunca llega a lo de detrás.
        for (k in List(6) { Key.Tab } + List(6) { Key.DirectionUp } + List(6) { Key.DirectionDown }) { root.performKeyInput { pressKey(k) }; rule.onNodeWithText("Película").assertIsNotFocused(); rule.onNodeWithText("Otra").assertIsNotFocused(); rule.onNode(isFocused()).assertExists() }
        while (rule.onAllNodes(isFocused() and hasClickAction()).fetchSemanticsNodes().isEmpty()) root.performKeyInput { pressKey(Key.DirectionDown) }
        root.performKeyInput { pressKey(Key.Enter) }
        rule.runOnIdle { assertEquals("se queda dentro", 1, did.size); check(did[0] in listOf("eliminar", "cancelar")) { did } ; did.clear(); sheet = Sheet("Otro", listOf(Option("Uno") { did += "uno" }, Option("Dos") { did += "dos" })) }
        root.performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.DirectionDown); pressKey(Key.Enter) }; rule.runOnIdle { assertEquals(listOf("dos"), did); assertEquals(null, sheet) }
    }
}
