package io.github.rohitkasanwal2708.stopwatch.internal

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The ways into the screen that are not the launcher icon: a long-press shortcut on the app's own
 * icon, and an optional notification. Both are set up on the background queue, after a call was
 * stored, never when the app starts.
 */
internal object EntryPoints {
    private val shortcutAdded = AtomicBoolean()

    /** An app turns it off with `<bool name="httpstopwatch_show_shortcut">false</bool>`. */
    fun addShortcutOnce(context: Context) {
        if (!shortcutAdded.compareAndSet(false, true)) return
        runCatching {
            if (!context.resources.getBoolean(R.bool.httpstopwatch_show_shortcut)) return
            val shortcut =
                ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
                    .setShortLabel(context.getString(R.string.httpstopwatch_launcher_label))
                    .setIcon(IconCompat.createWithResource(context, R.drawable.httpstopwatch_launcher))
                    .setIntent(StopwatchCore.intent(context).setAction(Intent.ACTION_VIEW))
                    .build()
            // add, not push: when the app's own shortcuts fill the list, ours is the one left out.
            ShortcutManagerCompat.addDynamicShortcuts(context, listOf(shortcut))
        }
    }

    /** Shows the latest call. Silently nothing when the app may not post notifications. */
    fun notify(
        context: Context,
        call: CallTiming,
    ) {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return
            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(context.getString(R.string.httpstopwatch_launcher_label))
                    .build(),
            )
            val open =
                PendingIntent.getActivity(context, 0, StopwatchCore.intent(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification =
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.httpstopwatch_ic_notification)
                    .setContentTitle(context.getString(R.string.httpstopwatch_launcher_label))
                    .setContentText("${call.httpStatus ?: call.error.orEmpty()} ${call.api} · ${call.steps.total.toLong()} ms")
                    .setContentIntent(open)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(false)
                    .build()
            @Suppress("MissingPermission") // Checked above; without the permission Android drops it.
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    private const val SHORTCUT_ID = "httpstopwatch_open"
    private const val CHANNEL_ID = "httpstopwatch"
    private const val NOTIFICATION_ID = 0x4854
}
