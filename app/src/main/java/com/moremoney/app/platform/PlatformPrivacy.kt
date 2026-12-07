package com.moremoney.app.platform

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.FragmentActivity
import com.moremoney.app.AppLanguage
import com.moremoney.app.R

object PlatformPrivacy {
    internal fun unlockAuthenticators(apiLevel: Int): Int {
        val biometric = if (apiLevel >= 30) BiometricManager.Authenticators.BIOMETRIC_STRONG
        else BiometricManager.Authenticators.BIOMETRIC_WEAK
        return biometric or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }

    fun setScreenProtection(activity: Activity, enabled: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        if (enabled) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!enabled)
    }

    fun canUnlock(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(unlockAuthenticators(Build.VERSION.SDK_INT)) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(
        activity: FragmentActivity,
        onUnlocked: () -> Unit,
        onError: (Int) -> Unit,
        language: AppLanguage = AppLanguage.SYSTEM,
    ): BiometricPrompt {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errorCode)
                }
            },
        )
        val strings = activity.localizedPlatformContext(language)
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(strings.getString(R.string.platform_unlock_title))
                .setSubtitle(strings.getString(R.string.platform_unlock_subtitle))
                .setAllowedAuthenticators(unlockAuthenticators(Build.VERSION.SDK_INT))
                .build(),
        )
        return prompt
    }

    @Suppress("DEPRECATION")
    fun applyHighRefreshPreference(activity: Activity) {
        if (activity.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return
        if (Build.VERSION.SDK_INT >= 35) {
            activity.window.decorView.doOnPreDraw { decor ->
                val content = decor.findViewById<ViewGroup>(android.R.id.content)
                val host = content?.getChildAt(0)
                val composeView = (host as? ViewGroup)?.getChildAt(0) ?: host ?: decor
                composeView.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH)
            }
            return
        }
        val display = activity.windowManager.defaultDisplay
        val mode = display.mode
        val refreshRate = display.supportedModes
            .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
            .maxOfOrNull { it.refreshRate }
            ?: return
        if (refreshRate > 60f) {
            activity.window.attributes = activity.window.attributes.apply {
                preferredRefreshRate = refreshRate
            }
        }
    }
}

object PlatformFeedback {
    fun tick(view: View) {
        if (Build.VERSION.SDK_INT >= 34 && view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)) return
        if (Build.VERSION.SDK_INT >= 30 && view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)) return
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun key(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun confirm(view: View) {
        val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.VIRTUAL_KEY
        view.performHapticFeedback(type)
    }

    fun reject(view: View) {
        val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT
        else HapticFeedbackConstants.LONG_PRESS
        view.performHapticFeedback(type)
    }
}
