package com.andplay.app.shizuku

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.andplay.app.R

/** Keeps the wireless-debugging pairing screen open while the user enters the system code. */
internal object HelperPairingNotification {
    private const val CHANNEL = "andplay_helper_pairing"
    private const val NOTIFICATION_ID = 371
    private const val INPUT = "pairing_details"
    private val details = Regex("([0-9]{1,5})\\s+([0-9]{6})")

    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.andplay_authorize), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val reply =
            PendingIntent.getBroadcast(
                context,
                NOTIFICATION_ID,
                Intent(context, HelperPairingReceiver::class.java),
                PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
        val input = RemoteInput.Builder(INPUT).setLabel(context.getString(R.string.andplay_helper_reply_hint)).build()
        val action =
            NotificationCompat.Action
                .Builder(0, context.getString(R.string.andplay_helper_enter), reply)
                .addRemoteInput(input)
                .setAllowGeneratedReplies(false)
                .build()
        manager.notify(
            NOTIFICATION_ID,
            builder(context, R.string.andplay_helper_reply_hint)
                .setTimeoutAfter(300_000)
                .addAction(action)
                .build(),
        )
    }

    fun submit(
        context: Context,
        intent: Intent,
    ) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(INPUT)?.trim() ?: return
        val (portText, code) = details.matchEntire(text)?.destructured ?: return show(context)
        val port = portText.toInt()
        if (port !in 1..65535) return show(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, builder(context, R.string.andplay_helper_working).build())
        val ready =
            runCatching { EmbeddedHelper.pair(context, port, code) && EmbeddedHelper.start(context, timeoutMs = 6_000) }
                .onFailure { android.util.Log.w("AndplayHelper", "Wireless debugging pairing failed: ${it.javaClass.simpleName}") }
                .getOrDefault(false)
        manager.notify(
            NOTIFICATION_ID,
            builder(context, if (ready) R.string.andplay_helper_ready else R.string.andplay_helper_failed)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun builder(
        context: Context,
        message: Int,
    ) = NotificationCompat
        .Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(context.getString(R.string.andplay_authorize))
        .setContentText(context.getString(message))
        .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(message)))
        .setVisibility(NotificationCompat.VISIBILITY_SECRET)
        .setOnlyAlertOnce(true)
        .setContentIntent(
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE)
            },
        )
}

class HelperPairingReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val result = goAsync()
        Thread({
            try {
                HelperPairingNotification.submit(context, intent)
            } finally {
                result.finish()
            }
        }, "andplay-helper-pairing").start()
    }
}
