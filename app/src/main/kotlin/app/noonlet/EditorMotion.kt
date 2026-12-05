package app.noonlet

import android.animation.ValueAnimator
import android.transition.ChangeBounds
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator

internal object EditorMotion {
    const val DURATION = 160L

    fun enabled(view: View) = view.isLaidOut && view.isAttachedToWindow && ValueAnimator.areAnimatorsEnabled()

    fun disclose(parent: ViewGroup) {
        if (!enabled(parent)) return
        TransitionManager.beginDelayedTransition(parent, ChangeBounds().apply {
            duration = DURATION
            interpolator = DecelerateInterpolator()
        })
    }

    fun finish(parent: ViewGroup) = TransitionManager.endTransitions(parent)
}
