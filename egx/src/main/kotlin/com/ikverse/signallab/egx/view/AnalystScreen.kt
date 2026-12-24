package com.ikverse.signallab.egx.view

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ikverse.signallab.egx.analyst.AskState
import com.ikverse.signallab.egx.analyst.HostException
import com.ikverse.signallab.egx.analyst.HostProbe
import com.ikverse.signallab.egx.analyst.PairedHost
import com.ikverse.signallab.egx.i18n.Tr
import com.ikverse.signallab.egx.ledger.AnalystAnswerRow
import kotlinx.coroutines.launch

/** The model's light Markdown, made plain for the screen: no bold marks, no heading hashes. */
fun plain(text: String): String = text.lines().joinToString("\n") { it.replace("**", "").replace(Regex("^#{1,6}\\s+"), "") }.trim()

/** Questions to start from, so the owner need not know what to ask. */
fun starterQuestions(tr: Tr): List<String> = listOf(
    tr.t("How are my strategies doing against cash and the EGX30?"),
    tr.t("Explain tomorrow's calls."),
    tr.t("Which dividends are coming, and is there news on them?"),
)

/** A question or an answer, laid out in the direction of the language it is written in, whatever the app's own. */
@Composable
private fun OwnDirection(text: String, style: TextStyle, color: Color) =
    Text(text, style = style.copy(textDirection = if (mostlyArabic(text)) TextDirection.Rtl else TextDirection.Ltr), color = color, modifier = Modifier.fillMaxWidth())

/** At least 44 dp to press, with the text in the middle of it. */
private fun Modifier.tappable(onClick: () -> Unit): Modifier = clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp).wrapContentHeight(Alignment.CenterVertically)

@Composable
fun AnalystPage(
    state: AskState,
    paired: PairedHost?,
    answers: List<AnalystAnswerRow>,
    hasConversation: Boolean,
    posture: Posture,
    tr: Tr,
    onProbe: suspend (String, String) -> HostProbe,
    onConfirm: (HostProbe) -> Unit,
    /** Scans ClaudeIn's QR code and pairs from it; a failure says why. */
    onScan: suspend () -> Unit,
    onForget: () -> Unit,
    onAsk: (String) -> Unit,
    onStop: () -> Unit,
    onNew: () -> Unit,
) {
    val c = LocalBoard.current
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    val ask: @Composable ColumnScope.() -> Unit = {

        Lead(tr.t("Ask about your strategies, calls and stocks. Claude answers on your PC, from this phone's own numbers."))
        if (paired == null) PairCard(tr, onProbe, onConfirm, onScan, scope)
        else {
            BoardCard {
                OutlinedTextField(question, { question = it }, label = { Text(tr.t("Your question")) }, modifier = Modifier.fillMaxWidth(), minLines = 2, shape = FieldShape)
                if (state is AskState.Running) SecondButton(tr.t("Stop"), onClick = onStop)
                else PrimaryButton(tr.t("Ask")) { if (question.isNotBlank()) { onAsk(question.trim()); question = "" } }
                if (hasConversation && state !is AskState.Running) Text(tr.t("New conversation"), style = Type.small, color = c.muted, modifier = Modifier.tappable(onNew))
            }
            if (state is AskState.Idle && !hasConversation) for (s in starterQuestions(tr)) Text("› $s", style = Type.body, color = c.ink, modifier = Modifier.fillMaxWidth().tappable { onAsk(s) })
            when (state) {
                is AskState.Running -> BoardCard {
                    OwnDirection(state.question, Type.small, c.muted)
                    Note(state.working?.let { tr.t("Working: %1\$s", it) } ?: tr.t("Thinking on your PC…"))
                    if (state.text.isNotEmpty()) OwnDirection(plain(state.text), Type.body, c.ink)
                }
                is AskState.Done -> BoardCard {
                    OwnDirection(state.question, Type.small, c.muted)
                    OwnDirection(plain(state.answer), Type.body, c.ink)
                }
                is AskState.Failed -> BoardCard {
                    OwnDirection(state.question, Type.small, c.muted)
                    Text(tr.t("The analyst could not answer."), style = Type.body, color = c.sell)
                    // The host's own words stay as they come, left to right.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Note(state.message) }
                }
                AskState.Idle -> {}
            }
        }
    }
    val past: @Composable ColumnScope.() -> Unit = {
        if (answers.isNotEmpty()) Text(tr.t("Earlier answers"), style = Type.small, color = c.muted)
        for (a in answers.take(20)) {
            var open by remember(a.id) { mutableStateOf(false) }
            BoardCard(onClick = { open = !open }) {
                OwnDirection(a.question, Type.nameSmall, c.ink)
                Note(dayYear(com.ikverse.signallab.egx.data.EgxTime.today(a.at), tr))
                if (open) OwnDirection(plain(a.answer), Type.body, c.ink)
            }
        }
        if (paired != null) BoardCard(tr.t("Your PC")) {
            Kv(tr.t("Address"), paired.address)
            Kv(tr.t("Fingerprint ends"), paired.pin.takeLast(6))
            SecondButton(tr.t("Forget this PC"), onClick = onForget)
        }
        BoardCard { Note(tr.t("The analyst only reads. It cannot place, change or delete anything. Not financial advice.")) }
    }
    Panes(posture, ask, past)
}

@Composable
private fun PairCard(tr: Tr, onProbe: suspend (String, String) -> HostProbe, onConfirm: (HostProbe) -> Unit, onScan: suspend () -> Unit, scope: kotlinx.coroutines.CoroutineScope) {
    val c = LocalBoard.current
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var probe by remember { mutableStateOf<HostProbe?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    BoardCard(tr.t("Pair with your PC")) {
        Note(tr.t("On the PC, open ClaudeIn and choose \"Pair a device…\" in its tray menu. Scan the QR code it shows, or type the address and code."))
        val p = probe
        if (p == null) {
            if (!busy) PrimaryButton(tr.t("Scan ClaudeIn's QR code")) {
                busy = true; error = null
                scope.launch {
                    try { onScan() } catch (e: Exception) { error = pairingError(e) }
                    busy = false
                }
            }
            OutlinedTextField(address, { address = it }, label = { Text(tr.t("Address")) }, singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(code, { code = it }, label = { Text(tr.t("Pairing code")) }, singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
            if (busy) Note(tr.t("Looking for the PC…"))
            else SecondButton(tr.t("Find the PC")) {
                busy = true; error = null
                scope.launch {
                    try { probe = onProbe(address, code) } catch (e: Exception) { error = pairingError(e) }
                    busy = false
                }
            }
            error?.let { e ->
                Text(tr.t("Could not pair."), style = Type.body, color = c.sell)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Note(e) }
            }
        } else {
            Text(tr.t("Does the PC's window show a fingerprint ending in %1\$s?", p.shortFingerprint), style = Type.body, color = c.ink)
            PrimaryButton(tr.t("Yes, pair")) { onConfirm(p); probe = null }
            SecondButton(tr.t("No")) { probe = null }
        }
    }
}

/**
 * What the pairing card shows for a failure. The host's own refusals are sentences already; anything else is a fault in
 * the app or a library, so its whole stack trace also goes to the phone's log (`adb logcat -s SignalLabEgx`).
 */
private fun pairingError(e: Exception): String {
    if (e !is HostException) Log.e("SignalLabEgx", "Pairing failed", e)
    return e.message ?: e.javaClass.simpleName
}
