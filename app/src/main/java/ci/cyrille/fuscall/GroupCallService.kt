package ci.cyrille.fuscall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService

class GroupCallService : InCallService() {
    override fun onCallAdded(call: Call) {
        CallManager.service = this
        CallManager.added(call)
        val intent = Intent(this, CallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (CallManager.state(call) == Call.STATE_RINGING) notifyIncoming(call, intent)
        else startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        CallManager.removed(call)
        getSystemService(NotificationManager::class.java).cancel(1)
    }

    private fun notifyIncoming(call: Call, intent: Intent) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("appels", "Appels entrants", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        nm.notify(1, Notification.Builder(this, "appels")
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle("Appel entrant")
            .setContentText(CallManager.label(call))
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build())
    }
}
