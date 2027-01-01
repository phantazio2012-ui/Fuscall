package ci.cyrille.fuscall

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Telephony.Sms
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast

/** Historique des SMS reçus et envoyés ; toucher une ligne permet de lire et répondre. */
class MessagesActivity : Activity() {
    private lateinit var list: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.appliquer(this)
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 14)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.fond()
            setPadding(pad, pad, pad, pad)
        }
        root.addView(Ui.texte(this, "Messages · appui long : retirer", 18f, Ui.BLEU)
            .apply { Ui.avecIcone(this, R.drawable.ic_message) })
        list = ListView(this)
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        if (checkSelfPermission(Manifest.permission.READ_SMS) !=
            PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.READ_SMS), 1)
        else load()
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) load()
        else Toast.makeText(this, "Accès aux SMS refusé. Voir Paramètres > Applications > Fuscall",
            Toast.LENGTH_LONG).show()
    }

    private fun load() {
        val lines = mutableListOf<String>()
        val numbers = mutableListOf<String>()
        val names = mutableListOf<String>()
        val ids = mutableListOf<String>()
        val hidden = getSharedPreferences("masques", MODE_PRIVATE)
        val bodies = mutableListOf<String>()
        contentResolver.query(Sms.CONTENT_URI,
            arrayOf(Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms._ID),
            null, null, Sms.DATE + " DESC")?.use {
            while (it.moveToNext() && lines.size < 200) {
                val number = it.getString(0) ?: continue
                val id = it.getString(4)
                if (hidden.contains(id)) continue
                val body = it.getString(1) ?: ""
                val type = when (it.getInt(3)) {
                    Sms.MESSAGE_TYPE_INBOX -> "Reçu"
                    Sms.MESSAGE_TYPE_SENT -> "Envoyé"
                    Sms.MESSAGE_TYPE_FAILED -> "Échec"
                    else -> "En attente"
                }
                val date = DateFormat.format("dd/MM HH:mm", it.getLong(2))
                val name = Names.find(this, number) ?: number
                val preview = body.replace('\n', ' ').let { t ->
                    if (t.length > 60) t.take(60) + "…" else t
                }
                names.add(name)
                ids.add(id)
                lines.add("$type · $date\n$preview")
                numbers.add(number)
                bodies.add(body)
            }
        }
        list.divider = null
        list.adapter = object : ArrayAdapter<String>(this, 0, lines) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                Ui.ligne(context, names[position], lines[position], "", Ui.GRIS)
        }
        list.setOnItemLongClickListener { _, _, i, _ ->
            AlertDialog.Builder(this).setTitle("Retirer ce message ?")
                .setMessage("Il disparaîtra de Fuscall. Pour l'effacer du téléphone, " +
                    "utilisez votre application de messagerie.")
                .setPositiveButton("Retirer") { _, _ ->
                    hidden.edit().putBoolean(ids[i], true).apply()
                    load()
                }
                .setNegativeButton("Annuler", null).show()
            true
        }
        list.setOnItemClickListener { _, _, i, _ ->
            setResult(RESULT_OK, Intent().putExtra("numero", numbers[i]).putExtra("texte", bodies[i]))
            finish()
        }
    }
}
