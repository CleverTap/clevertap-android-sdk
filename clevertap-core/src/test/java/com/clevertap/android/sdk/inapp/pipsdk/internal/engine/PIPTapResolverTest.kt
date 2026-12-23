package com.clevertap.android.sdk.inapp.pipsdk.internal.engine

import com.clevertap.android.sdk.inapp.pipsdk.PIPOnTapAction
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** Plain JVM test: every On tap mode × view × "click action set or not" (12 cases), plus each mode's controls rule. */
class PIPTapResolverTest {

    @Test
    fun `every mode, view and action combination has the expected outcome`() {
        val expected =
            listOf(
                Triple(PIPOnTapAction.CONTROLS, PIPViewMode.COMPACT, true) to PIPTapOutcome.REVEAL_CONTROLS,
                Triple(PIPOnTapAction.CONTROLS, PIPViewMode.COMPACT, false) to PIPTapOutcome.REVEAL_CONTROLS,
                Triple(PIPOnTapAction.CONTROLS, PIPViewMode.EXPANDED, true) to PIPTapOutcome.REVEAL_CONTROLS,
                Triple(PIPOnTapAction.CONTROLS, PIPViewMode.EXPANDED, false) to PIPTapOutcome.REVEAL_CONTROLS,
                Triple(PIPOnTapAction.REDIRECT, PIPViewMode.COMPACT, true) to PIPTapOutcome.RUN_ACTION,
                Triple(PIPOnTapAction.REDIRECT, PIPViewMode.COMPACT, false) to PIPTapOutcome.IGNORE,
                Triple(PIPOnTapAction.REDIRECT, PIPViewMode.EXPANDED, true) to PIPTapOutcome.RUN_ACTION,
                Triple(PIPOnTapAction.REDIRECT, PIPViewMode.EXPANDED, false) to PIPTapOutcome.IGNORE,
                Triple(PIPOnTapAction.EXPAND, PIPViewMode.COMPACT, true) to PIPTapOutcome.EXPAND,
                Triple(PIPOnTapAction.EXPAND, PIPViewMode.COMPACT, false) to PIPTapOutcome.EXPAND,
                Triple(PIPOnTapAction.EXPAND, PIPViewMode.EXPANDED, true) to PIPTapOutcome.COLLAPSE,
                Triple(PIPOnTapAction.EXPAND, PIPViewMode.EXPANDED, false) to PIPTapOutcome.COLLAPSE,
            )
        // Guard: the table must cover every combination, so a new mode or view fails here until it is added.
        assertEquals(PIPOnTapAction.entries.size * PIPViewMode.entries.size * 2, expected.size)

        for ((input, outcome) in expected) {
            val (onTap, viewMode, hasAction) = input
            assertEquals(
                outcome,
                resolveTap(onTap, viewMode, hasAction),
                "for $onTap / $viewMode / hasAction=$hasAction",
            )
        }
    }

    @Test
    fun `only redirect and expand keep the controls visible`() {
        assertFalse(PIPOnTapAction.CONTROLS.keepsControlsVisible)
        assertTrue(PIPOnTapAction.REDIRECT.keepsControlsVisible)
        assertTrue(PIPOnTapAction.EXPAND.keepsControlsVisible)
    }
}
