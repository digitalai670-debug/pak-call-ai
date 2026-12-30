package com.pakcall.ai.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.pakcall.ai.data.CallLogStore

class PhoneStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        CallLogStore.init(context)

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            ?: lastKnownNumber
            ?: "Unknown"

        if (number != "Unknown") {
            lastKnownNumber = number
        }

        val name = ContactLookup.getDisplayName(context, number)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                wasRinging = true
                CallOverlayService.show(
                    context = context,
                    number = number,
                    displayName = name,
                    mode = CallOverlayService.MODE_CALLER_ID,
                    status = if (CallLogStore.isBlocked(number)) "Blocked / Spam" else "Incoming Call"
                )
            }

            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                wasAnswered = true
            }

            TelephonyManager.EXTRA_STATE_IDLE -> {
                if (wasRinging) {
                    val status = if (wasAnswered) "Call Ended" else "Missed Call"
                    CallOverlayService.show(
                        context = context,
                        number = number,
                        displayName = name,
                        mode = CallOverlayService.MODE_POST_CALL,
                        status = status
                    )
                }
                wasRinging = false
                wasAnswered = false
                lastKnownNumber = null
            }
        }
    }

    companion object {
        private var wasRinging = false
        private var wasAnswered = false
        private var lastKnownNumber: String? = null
    }
}
