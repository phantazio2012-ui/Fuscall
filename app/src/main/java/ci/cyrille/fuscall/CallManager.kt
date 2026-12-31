package ci.cyrille.fuscall

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.widget.Toast

enum class Status { WAITING, CALLING, ONLINE, MISSED, LEFT }

/** Enchaîne : appeler -> attendre la réponse -> fusionner -> appeler le suivant. */
@SuppressLint("StaticFieldLeak")
object CallManager {
    val calls = mutableListOf<Call>()
    val names = mutableMapOf<String, String>()
    var service: GroupCallService? = null
    var onChange: (() -> Unit)? = null

    private val queue = ArrayDeque<String>()
    private val handler = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var waitingForCall = false
    private var current: Call? = null
    private var mergeTries = 0
    private var joining: Call? = null
    val members = mutableSetOf<String>()
    val roster = mutableListOf<String>()
    private val statuses = mutableMapOf<String, Status>()
    var sim: PhoneAccountHandle? = null

    val missed get() = roster.filter { statusOf(it).let { s -> s == Status.MISSED || s == Status.LEFT } }
    val busy get() = topCalls().isNotEmpty() || queue.isNotEmpty() || waitingForCall
    val dialing get() = current != null
    fun statusOf(n: String) = statuses[key(n)] ?: Status.WAITING
    fun clearRoster() { roster.clear(); statuses.clear(); members.clear() }

    private fun number(c: Call) = c.details.handle?.schemeSpecificPart

    fun recallMissed() {
        val again = missed
        again.forEach { statuses[key(it)] = Status.WAITING }
        members.addAll(again.map { key(it) })
        queue.addAll(again)
        next()
    }

    val remaining get() = queue.size

    @Suppress("DEPRECATION")
    fun state(c: Call) = c.state

    fun topCalls() = calls.filter { it.parent == null && state(it) != Call.STATE_DISCONNECTED }

    fun label(c: Call): String {
        if (c.details.hasProperty(Call.Details.PROPERTY_CONFERENCE))
            return "Conférence (${c.children.size} personnes)"
        val n = c.details.handle?.schemeSpecificPart ?: return "Inconnu"
        names[key(n)]?.let { return it }
        service?.let { s -> Names.find(s, n)?.let { return it } }
        // Nom transmis par l'opérateur, quand il le fournit.
        val network = c.details.callerDisplayName
        return if (network.isNullOrBlank()) n else "$network ($n)"
    }

    fun key(n: String) = n.filter { it.isDigit() }.takeLast(8)

    fun startGroup(context: Context, numbers: List<String>) {
        app = context.applicationContext
        handler.removeCallbacksAndMessages(null)
        queue.clear()
        queue.addAll(numbers)
        clearRoster()
        roster.addAll(numbers.distinctBy { key(it) })
        members.addAll(roster.map { key(it) })
        queue.clear()
        queue.addAll(roster)
        joining = null
        current = null
        waitingForCall = false
        mergeTries = 0
        next()
    }

    @SuppressLint("MissingPermission")
    private fun next() {
        val ctx = app ?: return
        if (current != null || joining != null || waitingForCall || queue.isEmpty()) return
        val top = topCalls()
        // Deux lignes séparées : il faut fusionner avant de composer un autre numéro.
        if (top.size >= 2) {
            if (++mergeTries > 3) {
                queue.clear()
                toast("Fusion refusée : limite atteinte ou non prise en charge par l'opérateur")
                return
            }
            merge()
            later(2500)
            return
        }
        mergeTries = 0
        val number = queue.removeFirst()
        waitingForCall = true
        statuses[key(number)] = Status.CALLING
        onChange?.invoke()
        try {
            ctx.getSystemService(TelecomManager::class.java)
                .placeCall(Uri.fromParts("tel", number, null), Bundle().apply {
                    sim?.let { putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
                })
            // Sans réponse après 35 secondes : on passe au suivant.
            handler.postDelayed({
                val c = current
                if (c != null && number(c)?.let { key(it) } == key(number)) c.disconnect()
                else if (waitingForCall) { waitingForCall = false; statuses[key(number)] = Status.MISSED; next() }
            }, 35_000)
        } catch (e: SecurityException) {
            waitingForCall = false
            toast("Autorisation d'appel refusée")
        }
    }

    fun added(c: Call) {
        // Appel étranger au dernier groupe terminé : on efface l'ancien tableau.
        if (!busy && number(c)?.let { key(it) } !in roster.map { key(it) }) clearRoster()
        calls.add(c)
        c.registerCallback(callback)
        if (waitingForCall && state(c) != Call.STATE_RINGING &&
            !c.details.hasProperty(Call.Details.PROPERTY_CONFERENCE)) {
            waitingForCall = false
            current = c
        }
        // Un membre du groupe qui rappelle rejoint la conférence automatiquement.
        val n = number(c)
        if (state(c) == Call.STATE_RINGING && n != null && key(n) in members &&
            current == null && joining == null && !waitingForCall &&
            topCalls().any { it != c }) {
            joining = c
            c.answer(0)
        }
        changed(c)
    }

    fun removed(c: Call) {
        c.unregisterCallback(callback)
        calls.remove(c)
        if (c == current) ended()
        if (c == joining) { joining = null; ended() }
        if (calls.isEmpty() && queue.isEmpty()) waitingForCall = false
        onChange?.invoke()
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = changed(call)
        override fun onChildrenChanged(call: Call, children: List<Call>) { onChange?.invoke() }
        override fun onDetailsChanged(call: Call, details: Call.Details) { onChange?.invoke() }
    }

    private fun changed(c: Call) {
        val n = number(c)
        // Double SIM : si Android attend encore le choix, on utilise la SIM choisie.
        if (state(c) == Call.STATE_SELECT_PHONE_ACCOUNT) sim?.let { c.phoneAccountSelected(it, false) }
        if (n != null && !c.details.hasProperty(Call.Details.PROPERTY_CONFERENCE) &&
            roster.any { key(it) == key(n) }) {
            when (state(c)) {
                Call.STATE_DIALING, Call.STATE_CONNECTING -> statuses[key(n)] = Status.CALLING
                Call.STATE_ACTIVE -> statuses[key(n)] = Status.ONLINE
                Call.STATE_DISCONNECTED -> statuses[key(n)] =
                    if (statuses[key(n)] == Status.ONLINE || statuses[key(n)] == Status.LEFT)
                        Status.LEFT else Status.MISSED
            }
        }
        if (c == joining && state(c) == Call.STATE_ACTIVE) {
            joining = null
            later(800) { merge(); later(2500) }
        }
        if (c == current) when (state(c)) {
            Call.STATE_ACTIVE -> {
                current = null
                later(800) { merge(); later(2500) }
            }
            Call.STATE_DISCONNECTED -> ended()
        }
        onChange?.invoke()
    }

    /** Pas de réponse ou occupé : on reprend le groupe et on passe au suivant. */
    private fun ended() {
        current = null
        later(1000) {
            topCalls().firstOrNull { state(it) == Call.STATE_HOLDING }?.unhold()
            later(1500)
        }
    }

    fun merge() {
        val top = topCalls()
        if (top.size < 2) return
        val base = top.firstOrNull { it.details.hasProperty(Call.Details.PROPERTY_CONFERENCE) }
            ?: top[0]
        val other = top.first { it != base }
        if (base.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) base.mergeConference()
        else base.conference(other)
    }

    fun skip() { current?.disconnect() }

    fun hangUpAll() {
        queue.clear()
        handler.removeCallbacksAndMessages(null)
        waitingForCall = false
        current = null
        joining = null
        members.clear()
        roster.filter { statusOf(it) == Status.WAITING }.forEach { statuses[key(it)] = Status.MISSED }
        topCalls().forEach {
            if (state(it) == Call.STATE_RINGING) it.reject(false, null) else it.disconnect()
        }
    }

    private fun later(ms: Long, block: () -> Unit = { next() }) {
        handler.postDelayed({ block() }, ms)
    }

    private fun toast(m: String) {
        app?.let { Toast.makeText(it, m, Toast.LENGTH_LONG).show() }
    }
}
