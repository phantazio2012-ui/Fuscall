package ci.cyrille.fuscall

import android.app.Activity
import android.app.NotificationManager
import android.graphics.Color
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class CallActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var answer: Button
    private var speaker = false
    private var muted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D47A1"))
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        status = TextView(this).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 64)
        }
        root.addView(status)
        fun button(text: String, action: () -> Unit) = Button(this).apply {
            this.text = text
            setOnClickListener { action() }
            root.addView(this)
        }
        answer = button("Répondre") {
            CallManager.topCalls().firstOrNull { CallManager.state(it) == Call.STATE_RINGING }
                ?.answer(0)
            getSystemService(NotificationManager::class.java).cancel(1)
        }
        button("Haut-parleur") {
            speaker = !speaker
            @Suppress("DEPRECATION")
            CallManager.service?.setAudioRoute(
                if (speaker) CallAudioState.ROUTE_SPEAKER
                else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
        }
        button("Micro coupé / activé") {
            muted = !muted
            CallManager.service?.setMuted(muted)
        }
        button("Fusionner") { CallManager.merge() }
        button("Passer ce correspondant") { CallManager.skip() }
        button("Rappeler les absents") { CallManager.recallMissed() }
        button("Raccrocher tout") { CallManager.hangUpAll() }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        CallManager.onChange = { refresh() }
        refresh()
    }

    override fun onPause() {
        CallManager.onChange = null
        super.onPause()
    }

    private fun refresh() {
        val top = CallManager.topCalls()
        if (top.isEmpty() && CallManager.remaining == 0) { finish(); return }
        answer.visibility = if (top.any { CallManager.state(it) == Call.STATE_RINGING })
            Button.VISIBLE else Button.GONE
        status.text = top.joinToString("\n") {
            val s = when (CallManager.state(it)) {
                Call.STATE_RINGING -> "appel entrant"
                Call.STATE_DIALING, Call.STATE_CONNECTING -> "appel en cours…"
                Call.STATE_ACTIVE -> "en ligne"
                Call.STATE_HOLDING -> "en attente"
                else -> "…"
            }
            "${CallManager.label(it)} : $s"
        } + "\n\nRestant à appeler : ${CallManager.remaining}" +
            "\nAbsents : ${CallManager.missed.joinToString { CallManager.names[CallManager.key(it)] ?: it }}"
    }
}
