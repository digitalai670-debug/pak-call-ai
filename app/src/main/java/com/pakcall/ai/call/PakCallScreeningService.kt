package com.pakcall.ai.call

import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import com.pakcall.ai.data.CallLogStore
import com.pakcall.ai.data.ScreenedCall

class PakCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        CallLogStore.init(this)

        val number = callDetails.handle?.schemeSpecificPart ?: "Unknown"
        val isIncoming = callDetails.callDirection == Call.Details.DIRECTION_INCOMING
        val displayName = ContactLookup.getDisplayName(this, number)
        val isBlocked = CallLogStore.isBlocked(number)

        Log.d(TAG, "Screening ${if (isIncoming) "INCOMING" else "OUTGOING"} call: $displayName ($number) blocked=$isBlocked")

        respondToCall(
            callDetails,
            if (isBlocked) {
                CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipCallLog(false)
                    .setSkipNotification(true)
                    .build()
            } else {
                CallResponse.Builder()
                    .setDisallowCall(false)
                    .setRejectCall(false)
                    .setSkipCallLog(false)
                    .setSkipNotification(false)
                    .build()
            }
        )

        if (isIncoming) {
            CallOverlayService.show(
                context = this,
                number = number,
                displayName = displayName,
                mode = CallOverlayService.MODE_CALLER_ID,
                status = if (isBlocked) "Blocked Spam" else "Screened · Allowed"
            )
        }

        CallLogStore.record(
            ScreenedCall(
                number = number,
                displayName = displayName,
                timestampMillis = System.currentTimeMillis(),
                action = if (isBlocked) "BLOCKED" else "ALLOWED",
                note = if (isBlocked) "Blocked by your blocklist" else "Allowed incoming call"
            )
        )
    }

    companion object {
        private const val TAG = "PakCallScreening"
    }
}
