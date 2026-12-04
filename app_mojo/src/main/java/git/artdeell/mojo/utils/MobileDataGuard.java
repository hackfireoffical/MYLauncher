package git.artdeell.mojo.utils;

import android.content.Context;
import android.net.ConnectivityManager;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import git.artdeell.mojo.R;

/** Asks for confirmation before large downloads when the connection is metered. */
public final class MobileDataGuard {
    private MobileDataGuard() {}

    public static boolean isMetered(@NonNull Context context) {
        try {
            ConnectivityManager manager =
                    (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            return manager != null && manager.isActiveNetworkMetered();
        } catch (SecurityException e) {
            return false;
        }
    }

    /** Run the action right away on an unmetered connection, otherwise after the user confirms. */
    public static void confirm(@NonNull Context context, @NonNull Runnable proceed) {
        if (!isMetered(context)) {
            proceed.run();
            return;
        }
        new AlertDialog.Builder(context)
                .setTitle(R.string.vm_mobile_data_title)
                .setMessage(R.string.vm_mobile_data_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.vm_mobile_data_continue, (d, w) -> proceed.run())
                .show();
    }
}
