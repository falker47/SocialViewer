package io.github.falker47.socialviewer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedDocumentGateTest {
    private val failed = EmbedSignal.Failed(EmbedErrorCode.TIMEOUT)

    private fun gate(key: Int = 1) = EmbedDocumentGate().also { it.begin(key) }

    @Test fun signalBeforeCommitIsIgnored() {
        val g = gate()
        assertNull(g.onSignal(EmbedSignal.Ready))
        assertNull(g.onSignal(failed))
        assertTrue(g.mayReveal(1))
    }

    @Test fun readyAfterCommitReveals() {
        val g = gate().also { it.commit() }
        assertEquals(EmbedDocumentGate.Action.Reveal, g.onSignal(EmbedSignal.Ready))
    }

    @Test fun failedAfterCommitReportsOnceAndBlocksReveal() {
        val g = gate().also { it.commit() }
        assertEquals(EmbedDocumentGate.Action.Report(EmbedErrorCode.TIMEOUT), g.onSignal(failed))
        assertNull(g.onSignal(failed))
        assertNull(g.onSignal(EmbedSignal.Ready))
        assertFalse(g.mayReveal(1))
    }

    @Test fun documentChangeResetsEverything() {
        val g = gate(1).also { it.commit() }
        g.onSignal(failed)
        g.begin(2)
        assertNull("stale signal from the outgoing document", g.onSignal(failed))
        assertTrue(g.mayReveal(2))
        assertFalse(g.mayReveal(1))
        g.commit()
        assertEquals(EmbedDocumentGate.Action.Reveal, g.onSignal(EmbedSignal.Ready))
    }

    @Test fun cookieReloadResetsCommitAndFailure() {
        val g = gate(1).also { it.commit() }
        g.onSignal(failed)
        g.begin(1)
        assertTrue(g.mayReveal(1))
        assertNull("late title from the first load", g.onSignal(EmbedSignal.Ready))
        g.commit()
        assertEquals(EmbedDocumentGate.Action.Reveal, g.onSignal(EmbedSignal.Ready))
    }

    @Test fun loadFailureBeforeRevealReportsTimeoutOnce() {
        val g = gate().also { it.commit() }
        assertEquals(EmbedDocumentGate.Action.Report(EmbedErrorCode.TIMEOUT), g.onLoadFailure())
        assertNull(g.onLoadFailure())
        assertNull("a later ready cannot hide the failure", g.onSignal(EmbedSignal.Ready))
        assertFalse(g.mayReveal(1))
    }

    @Test fun loadFailureBeforeCommitIsIgnored() {
        val g = gate()
        assertNull("still the outgoing document's loads", g.onLoadFailure())
        assertTrue(g.mayReveal(1))
    }

    @Test fun loadFailureAfterRevealIsIgnored() {
        val g = gate().also { it.commit() }
        g.onRevealed(1)
        assertNull(g.onLoadFailure())
        assertTrue(g.mayReveal(1))
    }

    @Test fun reloadRearmsTheLoadFailureCheck() {
        val g = gate(1).also { it.commit() }
        g.onRevealed(1)
        g.begin(1)
        g.commit()
        assertEquals(EmbedDocumentGate.Action.Report(EmbedErrorCode.TIMEOUT), g.onLoadFailure())
    }

    @Test fun revealOfAnOutgoingDocumentDoesNotDisarmTheCurrentOne() {
        val g = gate(1).also { it.commit() }
        g.begin(2)
        g.onRevealed(1)
        g.commit()
        assertEquals(EmbedDocumentGate.Action.Report(EmbedErrorCode.TIMEOUT), g.onLoadFailure())
    }
}
