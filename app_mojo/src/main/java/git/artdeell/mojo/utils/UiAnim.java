package git.artdeell.mojo.utils;

import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LayoutAnimationController;

import androidx.annotation.NonNull;

import git.artdeell.mojo.R;

/** Small helpers for the launcher's UI animations. */
public final class UiAnim {
    private static final float PRESS_SCALE = 0.97f;
    private static final long PRESS_DURATION = 90L;

    private UiAnim() {}

    /** Scale a view slightly down while it is pressed. */
    public static void animatePress(@NonNull View view, boolean pressed) {
        float target = pressed ? PRESS_SCALE : 1f;
        view.animate().cancel();
        view.animate()
                .scaleX(target)
                .scaleY(target)
                .setDuration(PRESS_DURATION)
                .start();
    }

    /** Fade the views in one after another while sliding them up a little. */
    public static void staggerIn(@NonNull View... views) {
        long delay = 0L;
        for (View view : views) {
            if (view == null) continue;
            float offset = view.getResources().getDisplayMetrics().density * 14f;
            view.setAlpha(0f);
            view.setTranslationY(offset);
            view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(delay)
                    .setDuration(280L)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
            delay += 45L;
        }
    }

    /** Make the children of a group slide in with a stagger the next time it is laid out. */
    public static void staggerChildren(@NonNull ViewGroup group) {
        LayoutAnimationController controller =
                AnimationUtils.loadLayoutAnimation(group.getContext(), R.anim.layout_item_enter);
        group.setLayoutAnimation(controller);
        group.scheduleLayoutAnimation();
    }

    /** Cross-fade a content swap by fading the view in. */
    public static void fadeIn(@NonNull View view) {
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(200L).start();
    }
}
