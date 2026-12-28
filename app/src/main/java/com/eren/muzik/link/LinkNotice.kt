package com.eren.muzik.link

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.eren.muzik.MainActivity
import com.eren.muzik.MuzikApp
import com.eren.muzik.R

/** Uygulama ekranda değilken bağlanmak isteyen bilgisayarın bildirimi. */
class LinkNotice(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun show(ask: PcAsk?) {
        if (ask == null) {
            manager.cancel(ID)
            return
        }
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.pc_title), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun answer(yes: Boolean) = PendingIntent.getBroadcast(context, if (yes) 3 else 4, Intent(context, LinkAnswer::class.java).putExtra(YES, yes).putExtra(CODE, ask.code), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle(ask.name).setContentText(context.getString(R.string.pc_asks, ask.code))
            .setContentIntent(open).setPriority(NotificationCompat.PRIORITY_HIGH).setTimeoutAfter(120_000)
            .addAction(NotificationCompat.Action.Builder(null, context.getString(R.string.pc_reject), answer(false)).build())
            // Kilitli telefonda başkası onaylayamasın.
            .addAction(NotificationCompat.Action.Builder(null, context.getString(R.string.pc_approve), answer(true)).setAuthenticationRequired(true).build())
        try {
            manager.notify(ID, note.build())
        } catch (_: SecurityException) {
            // Bildirim izni yok; uygulama açılınca ışık yanar.
        }
    }

    internal companion object {
        const val CHANNEL = "bilgisayar"
        const val ID = 47
        const val YES = "yes"
        const val CODE = "code"
    }
}

class LinkAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val link = (context.applicationContext as MuzikApp).container.pcLink
        // Eski bildirimin düğmesi yeni isteği onaylamasın.
        if (link.view.value.ask?.code != intent.getStringExtra(LinkNotice.CODE)) return
        if (intent.getBooleanExtra(LinkNotice.YES, false)) link.approve() else link.reject()
    }
}
