package ci.cyrille.fuscall

import android.app.Activity
import android.app.NotificationManager
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView

class CallActivity : Activity() {
    private lateinit var title: android.widget.TextView
    private lateinit var subtitle: android.widget.TextView
    private lateinit var people: LinearLayout
    private lateinit var answer: Button
    private lateinit var speakerButton: Button
    private lateinit var micButton: Button
    private lateinit var skip: Button
    private lateinit var recall: Button
    private lateinit var merge: Button
    private lateinit var end: Button
    private lateinit var controls: LinearLayout
    private var speaker = false
    private var muted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = { v: Int -> Ui.dp(this, v) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.FOND)
            setPadding(d(16), d(24), d(16), d(16))
        }
        title = Ui.texte(this, "", 24f).apply { gravity = Gravity.CENTER }
        subtitle = Ui.texte(this, "", 16f, Ui.GRIS).apply {
            gravity = Gravity.CENTER
            setPadding(0, d(4), 0, d(16))
        }
        people = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(title)
        root.addView(subtitle)
        root.addView(ScrollView(this).apply { addView(people) },
            LinearLayout.LayoutParams(-1, 0, 1f))

        answer = Ui.bouton(this, "Répondre", Ui.VERT) {
            CallManager.topCalls().firstOrNull { CallManager.state(it) == Call.STATE_RINGING }
                ?.answer(0)
            getSystemService(NotificationManager::class.java).cancel(1)
        }
        speakerButton = Ui.bouton(this, "Haut-parleur") {
            speaker = !speaker
            @Suppress("DEPRECATION")
            CallManager.service?.setAudioRoute(
                if (speaker) CallAudioState.ROUTE_SPEAKER
                else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
            refresh()
        }
        micButton = Ui.bouton(this, "Couper mon micro") {
            muted = !muted
            CallManager.service?.setMuted(muted)
            refresh()
        }
        skip = Ui.bouton(this, "Passer au suivant") { CallManager.skip() }
        merge = Ui.bouton(this, "Réunir les appels") { CallManager.merge() }
        recall = Ui.bouton(this, "Rappeler les absents") { CallManager.recallMissed() }
        end = Ui.bouton(this, "", Ui.ROUGE) {
            if (CallManager.busy) CallManager.hangUpAll()
            else { CallManager.clearRoster(); finish() }
        }

        listOf(answer to R.drawable.ic_call, speakerButton to R.drawable.ic_speaker,
            micButton to R.drawable.ic_mic, skip to R.drawable.ic_skip,
            merge to R.drawable.ic_merge, recall to R.drawable.ic_refresh,
            end to R.drawable.ic_call).forEach { (b, icon) -> Ui.avecIcone(b, icon) }

        fun row(vararg views: View) = LinearLayout(this).apply {
            views.forEach {
                addView(it, LinearLayout.LayoutParams(0, -1, 1f).apply {
                    setMargins(d(4), d(4), d(4), d(4))
                })
            }
        }
        controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(row(speakerButton, micButton))
            addView(row(skip, merge))
        }
        root.addView(row(answer))
        root.addView(controls)
        root.addView(row(recall))
        root.addView(row(end))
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

    private fun show(v: View, visible: Boolean) {
        v.visibility = if (visible) View.VISIBLE else View.GONE
        // La ligne entière disparaît quand son seul bouton est caché.
        if (v == answer || v == recall) (v.parent as View).visibility = v.visibility
    }

    private fun card(name: String, status: String, color: Int) {
        val box = LinearLayout(this).apply {
            background = Ui.rond(this@CallActivity, Ui.CARTE)
            gravity = Gravity.CENTER_VERTICAL
            val p = Ui.dp(this@CallActivity, 14)
            setPadding(p, p, p, p)
        }
        val label = Ui.texte(this, name, 17f)
        Ui.avecIcone(label, R.drawable.ic_person, Ui.BLEU)
        box.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(Ui.texte(this, status, 14f, color))
        people.addView(box, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = Ui.dp(this@CallActivity, 8)
        })
    }

    private fun refresh() {
        val top = CallManager.topCalls()
        val busy = CallManager.busy
        val roster = CallManager.roster
        if (!busy && roster.isEmpty()) { finish(); return }
        people.removeAllViews()
        if (roster.isEmpty()) {
            top.forEach {
                val ringing = CallManager.state(it) == Call.STATE_RINGING
                card(CallManager.label(it), if (ringing) "Vous appelle" else "En ligne", Ui.ORANGE)
            }
            title.text = "Appel"
            subtitle.text = ""
        } else {
            roster.forEach {
                val (label, color) = when (CallManager.statusOf(it)) {
                    Status.WAITING -> "En attente" to Ui.GRIS
                    Status.CALLING -> "Appel en cours…" to Ui.ORANGE
                    Status.ONLINE -> "En ligne" to Ui.VERT
                    Status.MISSED -> "Pas de réponse" to Ui.ROUGE
                    Status.LEFT -> "A raccroché" to Ui.GRIS
                }
                card(CallManager.names[CallManager.key(it)] ?: it, label, color)
            }
            val online = roster.count { CallManager.statusOf(it) == Status.ONLINE }
            title.text = if (busy) "Appel de groupe" else "Appel terminé"
            subtitle.text = "$online en ligne sur ${roster.size}"
        }
        show(answer, top.any { CallManager.state(it) == Call.STATE_RINGING })
        show(controls, busy)
        // D'abord les appels : les réglages n'apparaissent qu'une fois quelqu'un en ligne.
        val connected = top.any { CallManager.state(it) == Call.STATE_ACTIVE ||
            CallManager.state(it) == Call.STATE_HOLDING }
        show(speakerButton.parent as View, connected)
        merge.visibility = if (connected) View.VISIBLE else View.GONE
        skip.isEnabled = CallManager.dialing
        skip.alpha = if (skip.isEnabled) 1f else 0.4f
        merge.isEnabled = top.size >= 2
        merge.alpha = if (merge.isEnabled) 1f else 0.4f
        show(recall, CallManager.missed.isNotEmpty())
        speakerButton.text = if (speaker) "Haut-parleur activé" else "Haut-parleur"
        micButton.text = if (muted) "Réactiver mon micro" else "Couper mon micro"
        end.text = if (busy) "Raccrocher tout" else "Fermer"
    }
}
