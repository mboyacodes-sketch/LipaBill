package com.lipabill.app.ui.permissions

import android.content.Context
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.prefs.SecurePreferences
import com.lipabill.app.ui.privacy.RecordingCapture
import com.lipabill.app.ussd.PaymentWallet
import com.lipabill.app.ussd.SimLine
import com.lipabill.app.ussd.SimLineHelper

/**
 * Debug / sideload only. When on, Send, Pay, Repeat, and Scan can open on an
 * emulator or a phone with no matching wallet SIM. Play release ignores this.
 * Debug still never dials USSD.
 */
object DebugPaymentGates {
    /** Stable id so a demo line never collides with a real subscription. */
    const val DEMO_SUBSCRIPTION_ID = 9_001

    fun open(preferences: SecurePreferences): Boolean =
        RecordingCapture.available && preferences.debugOpenPaymentGates

    fun demoPayLine(region: AppRegion): SimLine? {
        if (!region.canSendPay) return null
        val wallet = PaymentWallet.forRegion(region).firstOrNull {
            it.ledgerSource == region.primaryWallet
        } ?: PaymentWallet.forRegion(region).firstOrNull() ?: return null
        val mnc = wallet.mncs.minOrNull()
        return SimLine(
            subscriptionId = DEMO_SUBSCRIPTION_ID,
            simSlotIndex = 0,
            displayName = wallet.networkName,
            carrierName = wallet.networkName,
            numberHint = null,
            label = "Demo · ${wallet.badge}",
            isSafaricom = wallet == PaymentWallet.SAFARICOM_MPESA,
            mcc = wallet.mcc,
            mnc = mnc
        )
    }

    /**
     * Real SIMs, plus a demo pay line when [gatesOpen] and none of [realLines]
     * can dial for [region].
     */
    fun paymentLines(
        region: AppRegion,
        realLines: List<SimLine>,
        gatesOpen: Boolean
    ): List<SimLine> {
        if (!gatesOpen) return realLines
        if (realLines.any { it.isPayEligible(region) }) return realLines
        val demo = demoPayLine(region) ?: return realLines
        return realLines + demo
    }
}

fun Context.debugPaymentGatesOpen(): Boolean {
    if (!RecordingCapture.available) return false
    val prefs = (applicationContext as? LipaBillApp)?.securePreferences
    return prefs?.debugOpenPaymentGates ?: true
}

/** Active SIMs for payment UI, with a demo pay line when debug gates are open. */
fun Context.paymentSimLines(region: AppRegion): List<SimLine> {
    val real = if (SimLineHelper.hasPhoneStatePermission(this)) {
        SimLineHelper.listActiveLines(this, region)
    } else {
        emptyList()
    }
    return DebugPaymentGates.paymentLines(region, real, debugPaymentGatesOpen())
}
