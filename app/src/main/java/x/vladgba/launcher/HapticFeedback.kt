package x.vladgba.launcher

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants

/** Uses the launcher's own setting, independently of Android's touch feedback setting. */
fun Context.launcherHapticFeedback(feedback: Int) {
    val duration = if (feedback == HapticFeedbackConstants.LONG_PRESS) 35L else 15L
    val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    if (vibrator.hasVibrator()) {
        vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
