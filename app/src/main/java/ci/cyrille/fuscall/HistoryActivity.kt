package ci.cyrille.fuscall

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.provider.CallLog.Calls
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView

/** Journal des appels du téléphone ; toucher une ligne permet de rappeler. */
class HistoryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.appliquer(this)
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 14)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.fond()
            setPadding(pad, pad, pad, pad)
        }
        root.addView(Ui.texte(this, "Historique des appels", 22f, Ui.BLEU)
            .apply { Ui.avecIcone(this, R.drawable.ic_history) })
        val list = ListView(this)
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) !=
            PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.READ_CALL_LOG), 1)
        else load(list)
        list.tag = "liste"
        this.list = list
    }

    private lateinit var list: ListView

    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) load(list)
    }

    private fun load(view: ListView) {
        val lines = mutableListOf<String>()
        val numbers = mutableListOf<String>()
        val names = mutableListOf<String>()
        val missed = mutableListOf<Boolean>()
        contentResolver.query(Calls.CONTENT_URI,
            arrayOf(Calls.NUMBER, Calls.CACHED_NAME, Calls.TYPE, Calls.DATE, Calls.DURATION),
            null, null, Calls.DATE + " DESC")?.use {
            while (it.moveToNext() && lines.size < 200) {
                val number = it.getString(0) ?: continue
                val name = it.getString(1)?.takeIf { n -> n.isNotBlank() }
                    ?: Names.find(this, number) ?: number
                val type = when (it.getInt(2)) {
                    Calls.INCOMING_TYPE -> "Reçu"
                    Calls.OUTGOING_TYPE -> "Émis"
                    Calls.MISSED_TYPE -> "Manqué"
                    Calls.REJECTED_TYPE -> "Refusé"
                    else -> "Appel"
                }
                val date = DateFormat.format("dd/MM HH:mm", it.getLong(3))
                val duration = DateUtils.formatElapsedTime(it.getLong(4))
                names.add(name)
                missed.add(type == "Manqué")
                lines.add("$type · $date · $duration")
                numbers.add(number)
            }
        }
        view.divider = null
        view.adapter = object : ArrayAdapter<String>(this, 0, lines) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                Ui.ligne(context, names[position], lines[position],
                    if (missed[position]) "Manqué" else "", Ui.ROUGE)
        }
        view.setOnItemClickListener { _, _, i, _ ->
            setResult(RESULT_OK, Intent().putExtra("numero", numbers[i]))
            finish()
        }
    }
}
