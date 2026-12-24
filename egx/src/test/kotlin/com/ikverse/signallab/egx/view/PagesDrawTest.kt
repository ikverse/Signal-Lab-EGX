package com.ikverse.signallab.egx.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.ikverse.signallab.egx.EgxPrefs
import com.ikverse.signallab.egx.Language
import com.ikverse.signallab.egx.analyst.AskState
import com.ikverse.signallab.egx.analyst.HostProbe
import com.ikverse.signallab.egx.data.DailyRow
import com.ikverse.signallab.egx.data.EgxDividend
import com.ikverse.signallab.egx.data.EgxTime
import com.ikverse.signallab.egx.i18n.Tr
import com.ikverse.signallab.egx.ledger.CallRow
import com.ikverse.signallab.egx.ledger.PaperDayRow
import com.ikverse.signallab.egx.ledger.PaperFillRow
import com.ikverse.signallab.egx.ledger.PickRow
import com.ikverse.signallab.egx.ledger.Records
import com.ikverse.signallab.egx.ledger.YardstickRow
import com.ikverse.signallab.engine.egx.EgxStrategies
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.YearMonth

/**
 * Every page under the pill menu is drawn in every posture, with a ledger that has started. A page that cannot be
 * measured (as the segmented switch once could not) crashes the app the moment it is swiped to; here it fails a test.
 * The detail pages are drawn the same way, in English and in Arabic, right to left.
 */
@RunWith(RobolectricTestRunner::class)
class PagesDrawTest {
    @get:Rule val rule = createComposeRule()

    private val thu = EgxTime.day(2026, 11, 12)
    private val en = Tr.ENGLISH
    private val prefs = EgxPrefs(money = 100_000.0, liveStart = EgxTime.day(2026, 2, 1))
    private val on = EgxPrefs.DEFAULT_ON
    private val levels = on.map { PaperDayRow(it, Records.LEVELS, thu, 43_800.0, 0.5, 100.0) }
    private val days = mapOf(
        Records.LEVELS to levels,
        Records.RULE to on.map { PaperDayRow(it, Records.RULE, thu, 46_300.0, 0.5, 0.0) },
        Records.LEVELS_DOUBLE to on.map { PaperDayRow(it, Records.LEVELS_DOUBLE, thu, 43_000.0, 0.5, 0.0) },
    )
    private val fills = listOf(PaperFillRow(EgxStrategies.calm.id, Records.LEVELS, thu, "COMI", true, 10.0, 100.0, "", 2.5))
    private val yard = listOf(YardstickRow(EgxStrategies.calm.id, thu, 1.16, 1.23, 1.0, 1.1, 1.2))

    @Test fun todayDraws() = drawInEveryPosture(0)
    @Test fun strategiesDraws() = drawInEveryPosture(1)
    @Test fun ledgerDraws() = drawInEveryPosture(2)
    @Test fun analystDraws() = drawInEveryPosture(3)
    @Test fun settingsDraws() = drawInEveryPosture(4)

    private val ar = Tr(Tr.parse(File("src/main/assets/egx/strings_ar.tsv").readText(Charsets.UTF_8)), Language.ARABIC)
    private val call = CallRow(thu, EgxStrategies.dividendRun.id, "EAST", "buy", 390, 12_500.0, 32.05, 31.70, 32.05, 29.25, 35.55, 39.05, "close",
        EgxTime.day(2026, 12, 8), EgxTime.day(2026, 12, 20), "dividend_announced", false, roundTrip = 0.005, atr = 0.70)
    private val midPick = PickRow(thu, EgxStrategies.midTerm.id, EgxStrategies.midTerm.registered.id, "EFID", 1, 50.0, 1.0, 49.5, 50.0, 44.85, null, null, 120, 50, null, 0.92, 1.0, 0.041, true)
    private val prices = List(300) { DailyRow(thu - (299 - it) * EgxTime.DAY_MS, 33.0, 31.0, 30.0 + it * 0.01, 1000.0) }
    private val chart = ChartData(prices.map { it.day }, prices.map { it.close }, setOf(thu))
    private val divs = listOf(EgxDividend(code = "EAST", amount = 1.6, lastCumDay = EgxTime.day(2026, 12, 8), paymentDay = EgxTime.day(2026, 12, 13)))

    @Test fun callPageDraws() = drawInBothLanguages { p, tr ->
        CallPage(callView(call, "Eastern Company", prefs, tr), p, tr, onBack = {}, onCopyAndOpen = {}, onTook = { _, _ -> }, chart = chart)
    }
    @Test fun pickPageDraws() = drawInBothLanguages { p, tr ->
        PickPage(pickCard(midPick, emptyList(), emptyList(), null, emptyList(), null, prefs, tr, "Edita"), p, tr, onBack = {}, onStock = {}, onShare = {}, chart = chart)
    }
    @Test fun stockPageDraws() = drawInBothLanguages { p, tr ->
        StockPage(stockView("EAST", "Eastern Company", prices, divs, listOf(call), emptyList(), call, ChartRange.YEAR, tr), p, tr, ChartRange.YEAR, {}) {}
    }
    @Test fun dividendPageDraws() = drawInBothLanguages { p, tr ->
        DividendPage(dividendMonth(divs, mapOf("EAST" to 32.0), setOf("EAST"), YearMonth.of(2026, 12), tr) { it }, p, tr, onMonth = {}, onStock = {}, onAdd = {}) {}
    }
    @Test fun picksOnTodayDraw() = drawInBothLanguages { p, tr ->
        TodayScreen(todayView(listOf(call), levels, yard, fills, prefs, emptyList(), tr, { it to it }, EgxTime.date(thu)), p, tr, onPlaced = {}, onOpen = {}, bottom = PaddingValues(0.dp),
            picks = picksView(listOf(midPick), emptyList(), emptyList(), null, emptyMap(), emptyList(), emptyMap(), prefs, tr) { it })
    }

    private fun drawInBothLanguages(page: @androidx.compose.runtime.Composable (Posture, Tr) -> Unit) {
        val shown = mutableStateOf(Posture.FOLDED to en)
        rule.setContent {
            val (p, tr) = shown.value
            CompositionLocalProvider(LocalLayoutDirection provides if (tr.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                BoardTheme(dark = true) { BoardPage { page(p, tr) } }
            }
        }
        for (tr in listOf(en, ar)) for (p in Posture.entries) {
            rule.runOnIdle { shown.value = p to tr }
            rule.waitForIdle()
        }
    }

    /** One composition per test (the rule allows one), switched through folded, unfolded and tabletop. */
    private fun drawInEveryPosture(page: Int) {
        val posture = mutableStateOf(Posture.FOLDED)
        rule.setContent {
            BoardTheme(dark = false) {
                BoardPage {
                    val p = posture.value
                    when (page) {
                        0 -> TodayScreen(todayView(emptyList(), levels, yard, fills, prefs, emptyList(), en, { it to it }, EgxTime.date(thu)),
                            p, en, onPlaced = {}, onOpen = {}, bottom = PaddingValues(0.dp))
                        1 -> StrategiesPage(strategyViews(levels, yard, fills, en), p, en, null) {}
                        2 -> LedgerPage(ledgerView(days, yard, mapOf(Records.LEVELS to fills), emptyList(), 14, prefs, en), p, en)
                        3 -> AnalystPage(AskState.Idle, null, emptyList(), false, p, en,
                            onProbe = { a, c -> HostProbe(a, c, "", null) }, onConfirm = {}, onScan = {}, onForget = {},
                            onAsk = {}, onStop = {}, onNew = {})
                        else -> SettingsPage(prefs, p, en, onChange = {}, onRunNow = {})
                    }
                }
            }
        }
        for (each in Posture.entries) {
            rule.runOnIdle { posture.value = each }
            rule.waitForIdle()
        }
    }
}
