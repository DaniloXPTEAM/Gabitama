package com.novoagentehb.app.ui.live

import com.novoagentehb.app.ui.live.LiveMicPermissionPolicy.Action
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Permission transitions shared by Chat and Home. Pure logic: proves the decisions, not the system
 * dialog or the device behaviour.
 */
class LiveMicPermissionPolicyUnitTest {

    @Test
    fun tapWithPermissionStartsLive() {
        assertEquals(Action.START_LIVE, LiveMicPermissionPolicy.onLiveTap(granted = true))
    }

    @Test
    fun tapWithoutPermissionRequestsIt() {
        assertEquals(Action.REQUEST_PERMISSION, LiveMicPermissionPolicy.onLiveTap(granted = false))
    }

    @Test
    fun grantAfterLiveTapStartsLive() {
        assertEquals(Action.START_LIVE, LiveMicPermissionPolicy.onPermissionResult(granted = true, liveRequestPending = true))
    }

    @Test
    fun denialAfterLiveTapReportsReasonOnBothScreens() {
        assertEquals(Action.REPORT_DENIED, LiveMicPermissionPolicy.onPermissionResult(granted = false, liveRequestPending = true))
    }

    @Test
    fun grantWithoutLiveRequestOnlyStartsDictation() {
        assertEquals(Action.IGNORE, LiveMicPermissionPolicy.onPermissionResult(granted = true, liveRequestPending = false))
    }

    @Test
    fun denialWithoutLiveRequestIsSilent() {
        assertEquals(Action.IGNORE, LiveMicPermissionPolicy.onPermissionResult(granted = false, liveRequestPending = false))
    }
}
