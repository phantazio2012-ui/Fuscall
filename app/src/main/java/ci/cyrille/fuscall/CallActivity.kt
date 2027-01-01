package ci.cyrille.fuscall

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class CallActivity : Activity() {
    private lateinit var header: LinearLayout
    private lateinit var timer: TextView
    private lateinit var people: LinearLayout
    private lateinit var tools: LinearLayout
    private lateinit var bottom: LinearLayout
    private var speaker = false
    private var muted = false
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            updateTimer()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.appliquer(this)
        super.onCreate(savedInstanceState)
        val p = Ui.dp(this, 16)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.fond()
            setPadding(p, p * 2, p, p)
        }
        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        timer = Ui.texte(this, "", 20f).apply {
            gravity = Gravity.CENTER
            setPadding(0, p / 2, 0, p)
        }
        people = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        bottom = LinearLayout(this).apply { gravity = Gravity.CENTER }
        root.addView(header)
        root.addView(timer)
        root.addView(ScrollView(this).apply { addView(people) },
            LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(tools)
        root.addView(bottom, LinearLayout.LayoutParams(-1, -2).apply { topMargin = p })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        CallManager.onChange = { refresh() }
        refresh()
        handler.post(tick)
    }

    override fun onPause() {
        CallManager.onChange = null
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun updateTimer() {
        val start = CallManager.topCalls().map { it.details.connectTimeMillis }
            .filter { it > 0 }.minOrNull()
        if (start != null) timer.text =
            DateUtils.formatElapsedTime((System.currentTimeMillis() - start) / 1000)
        else timer.text = if (CallManager.busy) "Appel en cours…" else "Appel terminé"
    }

    private fun card(name: String, status: String, color: Int, number: String? = null) {
        val pad = Ui.dp(this, 10)
        val box = LinearLayout(this).apply {
            background = Ui.rond(this@CallActivity, Ui.CARTE)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        box.addView(Ui.avatar(this, name, 40, number?.let { Names.photo(this, it) }))
        box.addView(Ui.texte(this, name, 16f).apply { setPadding(pad, 0, pad, 0) },
            LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(Ui.texte(this, status, 13f, color))
        people.addView(box, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = pad })
    }

    private fun toolRow(vararg buttons: View) {
        tools.addView(LinearLayout(this).apply {
            buttons.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@CallActivity, 12) })
    }

    private fun action(text: String, icon: Int, color: Int, run: () -> Unit) =
        Ui.rondAction(this, text, icon, color) { run(); refresh() }

    private fun refresh() {
        val top = CallManager.topCalls()
        val busy = CallManager.busy
        val roster = CallManager.roster
        if (!busy && roster.isEmpty()) { finish(); return }
        header.removeAllViews()
        people.removeAllViews()
        tools.removeAllViews()
        bottom.removeAllViews()

        val ringing = top.firstOrNull { CallManager.state(it) == Call.STATE_RINGING }
        val single = if (roster.size == 1) roster[0] else null
        val title = when {
            ringing != null -> CallManager.label(ringing)
            single != null -> CallManager.names[CallManager.key(single)] ?: single
            roster.size > 1 -> "Appel de groupe"
            else -> top.firstOrNull()?.let { CallManager.label(it) } ?: "Appel"
        }
        val shownNumber = ringing?.details?.handle?.schemeSpecificPart ?: single
            ?: if (roster.size > 1) null
            else top.firstOrNull()?.details?.handle?.schemeSpecificPart
        header.addView(Ui.avatar(this, title, if (roster.size > 1 && ringing == null) 72 else 120,
            shownNumber?.let { Names.photo(this, it) }))
        header.addView(Ui.texte(this, title, 26f).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@CallActivity, 12), 0, 0)
        })
        if (ringing != null) header.addView(Ui.texte(this, "Appel entrant", 15f, Ui.GRIS)
            .apply { gravity = Gravity.CENTER })
        if (roster.size > 1) {
            val online = roster.count { CallManager.statusOf(it) == Status.ONLINE }
            header.addView(Ui.texte(this, "$online en ligne sur ${roster.size}", 15f, Ui.GRIS)
                .apply { gravity = Gravity.CENTER })
            roster.forEach {
                val (label, color) = when (CallManager.statusOf(it)) {
                    Status.WAITING -> "En attente" to Ui.GRIS
                    Status.CALLING -> "Appel en cours…" to Ui.ORANGE
                    Status.ONLINE -> "En ligne" to Ui.VERT
                    Status.MISSED -> "Pas de réponse" to Ui.ROUGE
                    Status.LEFT -> "A raccroché" to Ui.GRIS
                }
                card(CallManager.names[CallManager.key(it)] ?: it, label, color, it)
            }
        }
        updateTimer()

        if (ringing != null) {
            listOf(
                action("Refuser", R.drawable.ic_call_end, Ui.ROUGE) { ringing.reject(false, null) },
                action("Répondre", R.drawable.ic_call, Ui.VERT) {
                    ringing.answer(0)
                    getSystemService(NotificationManager::class.java).cancel(1)
                }
            ).forEach { bottom.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
            return
        }

        val connected = top.any { CallManager.state(it) == Call.STATE_ACTIVE ||
            CallManager.state(it) == Call.STATE_HOLDING }
        if (connected) toolRow(
            action("Micro", R.drawable.ic_mic, if (muted) Ui.BLEU else Ui.BOUTON) {
                muted = !muted
                CallManager.service?.setMuted(muted)
            },
            action("Haut-parleur", R.drawable.ic_speaker, if (speaker) Ui.BLEU else Ui.BOUTON) {
                speaker = !speaker
                @Suppress("DEPRECATION")
                CallManager.service?.setAudioRoute(
                    if (speaker) CallAudioState.ROUTE_SPEAKER
                    else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
            },
            action("Clavier", R.drawable.ic_keypad, Ui.BOUTON) { dtmf() })
        val extra = mutableListOf<View>()
        if (CallManager.dialing && roster.size > 1) extra.add(
            action("Suivant", R.drawable.ic_skip, Ui.BOUTON) { CallManager.skip() })
        if (top.size >= 2) extra.add(
            action("Réunir", R.drawable.ic_merge, Ui.BOUTON) { CallManager.merge() })
        if (CallManager.missed.isNotEmpty()) extra.add(
            action("Rappeler", R.drawable.ic_refresh, Ui.BOUTON) { CallManager.recallMissed() })
        if (extra.isNotEmpty()) toolRow(*extra.toTypedArray())

        bottom.addView(if (busy)
            action("Raccrocher", R.drawable.ic_call_end, Ui.ROUGE) { CallManager.hangUpAll() }
            else Ui.rondAction(this, "Fermer", R.drawable.ic_back, Ui.BOUTON) {
                CallManager.clearRoster(); finish()
            })
    }

    /** Touches envoyées pendant l'appel (serveurs vocaux). */
    private fun dtmf() {
        val pad = Ui.clavier(this) { k ->
            val call = CallManager.topCalls()
                .firstOrNull { CallManager.state(it) == Call.STATE_ACTIVE }
            call?.playDtmfTone(k)
            handler.postDelayed({ call?.stopDtmfTone() }, 150)
        }
        pad.gravity = Gravity.CENTER
        AlertDialog.Builder(this).setView(pad).setPositiveButton("Fermer", null).show()
    }
}
