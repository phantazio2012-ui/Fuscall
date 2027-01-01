package ci.cyrille.fuscall

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.net.Uri
import android.telephony.SmsManager
import org.json.JSONArray
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.ContentValues
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telecom.TelecomManager
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

data class Contact(val name: String, val number: String)

class MainActivity : Activity() {
    private val all = mutableListOf<Contact>()
    private val shown = mutableListOf<Contact>()
    private val selected = LinkedHashSet<Contact>()
    private lateinit var list: ListView
    private lateinit var callButton: Button
    private lateinit var search: EditText
    private lateinit var adapter: ArrayAdapter<Contact>
    private var pendingText = ""
    private var typed = ""
    private val tabs = mutableListOf<Button>()
    private lateinit var number: TextView
    private lateinit var nameHint: TextView
    private lateinit var contactsPage: LinearLayout
    private lateinit var keypadPage: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.appliquer(this)
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.fond()
            setPadding(Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 14),
                Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 14))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.texte(this, "Fuscall", 28f, Ui.BLEU)
            .apply { Ui.avecIcone(this, R.drawable.ic_call) }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(Ui.bouton(this, "Modèle", Ui.BOUTON) { chooseTheme() }.apply {
            textSize = 12f
            minHeight = 0
            minimumHeight = 0
        })
        root.addView(top)
        root.addView(Ui.texte(this, "", 2f))
        root.addView(Ui.texte(this, "Cochez puis appelez · appui long pour modifier", 14f, Ui.GRIS))
        search = EditText(this).apply {
            hint = "Rechercher un nom ou un numéro"
            setTextColor(Ui.ENCRE)
            setHintTextColor(Ui.GRIS)
            setSingleLine()
            background = Ui.rond(this@MainActivity, Ui.CARTE)
            val h = Ui.dp(this@MainActivity, 16)
            setPadding(h, Ui.dp(this@MainActivity, 14), h, Ui.dp(this@MainActivity, 14))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filter()
            })
        }
        adapter = object : ArrayAdapter<Contact>(this, 0, shown) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val c = shown[position]
                val on = c in selected
                return Ui.ligne(context, c.name, c.number, if (on) "✓" else "○",
                    if (on) Ui.BLEU else Ui.GRIS, on)
            }
        }
        list = ListView(this).apply {
            adapter = this@MainActivity.adapter
            divider = null
            setOnItemClickListener { _, _, i, _ ->
                val c = shown[i]
                if (!selected.remove(c)) selected.add(c)
                this@MainActivity.adapter.notifyDataSetChanged()
                updateButton()
            }
            setOnItemLongClickListener { _, _, i, _ -> editContact(shown[i]); true }
        }
        callButton = Ui.bouton(this, "", Ui.VERT) { launchGroup() }
        Ui.avecIcone(callButton, R.drawable.ic_call)
        val row = LinearLayout(this)
        fun action(text: String, icon: Int, run: () -> Unit) = row.addView(Ui.menu(this, text, icon, run),
            LinearLayout.LayoutParams(0, -1, 1f).apply {
                setMargins(Ui.dp(this@MainActivity, 3), Ui.dp(this@MainActivity, 6),
                    Ui.dp(this@MainActivity, 3), Ui.dp(this@MainActivity, 6))
            })
        action("Mes groupes", R.drawable.ic_group) { showGroups() }
        action("Créer groupe", R.drawable.ic_save) { saveGroup() }
        action("Écrire", R.drawable.ic_message) { writeMessage() }
        root.addView(row)
        contactsPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        keypadPage = buildKeypad()
        keypadPage.visibility = View.GONE
        contactsPage.addView(search)
        contactsPage.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        contactsPage.addView(callButton)
        setContentView(root)
        root.addView(contactsPage, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(keypadPage, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(buildNav())
        updateButton()

        // Numéro reçu d'une autre application (rôle d'application Téléphone)
        intent?.data?.schemeSpecificPart?.let { n ->
            showPage(true)
            typed = n
            number.text = n
        }

        val perms = mutableListOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        requestPermissions(perms.toTypedArray(), 1)
        Updater.check(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Updater.ACTION_STATUS) Updater.onStatus(this, intent)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        if (code != 1) return
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED) loadContacts()
        else Toast.makeText(this, "Accès au répertoire refusé", Toast.LENGTH_LONG).show()
        askDefaultDialer()
    }

    // ---------- Clavier et menu du bas ----------

    private fun buildKeypad() = LinearLayout(this).apply {
        val c = this@MainActivity
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
        number = Ui.texte(c, "", 32f).apply {
            gravity = Gravity.CENTER
            setSingleLine()
        }
        nameHint = Ui.texte(c, "", 15f, Ui.GRIS).apply { gravity = Gravity.CENTER }
        addView(number, LinearLayout.LayoutParams(-1, -2))
        addView(nameHint, LinearLayout.LayoutParams(-1, -2))
        addView(Ui.clavier(c) { k -> type(typed + k) })
        val row = LinearLayout(c).apply { gravity = Gravity.TOP }
        listOf(
            Ui.rondAction(c, "Identifier", R.drawable.ic_search, Ui.BOUTON) {
                if (typed.length < 8) identify() else showIdentity(typed)
            },
            Ui.rondAction(c, "Appeler", R.drawable.ic_call, Ui.VERT) { callTyped() },
            Ui.rondAction(c, "Effacer", R.drawable.ic_back, Ui.BOUTON) { type(typed.dropLast(1)) }
        ).forEach { row.addView(it, LinearLayout.LayoutParams(Ui.dp(c, 98), -2)) }
        addView(row, LinearLayout.LayoutParams(-2, -2).apply { topMargin = Ui.dp(c, 8) })
    }

    private fun type(value: String) {
        typed = value
        number.text = value
        nameHint.text = if (value.length >= 8) nameOf(value) ?: "" else ""
    }

    private fun callTyped() {
        if (typed.isEmpty()) return toast("Composez un numéro")
        selected.clear()
        selected.add(Contact(nameOf(typed) ?: typed, typed))
        filter()
        updateButton()
        launchGroup()
    }

    private fun showPage(keypad: Boolean) {
        keypadPage.visibility = if (keypad) View.VISIBLE else View.GONE
        contactsPage.visibility = if (keypad) View.GONE else View.VISIBLE
        highlight(if (keypad) 2 else 0)
    }

    /** Onglet actif en couleur, les autres en gris. */
    private fun highlight(active: Int) {
        tabs.forEachIndexed { i, b ->
            val color = if (i == active) Ui.BLEU else Ui.GRIS
            b.setTextColor(color)
            b.compoundDrawables[1]?.setTint(color)
        }
    }

    private fun buildNav() = LinearLayout(this).apply {
        val c = this@MainActivity
        tabs.clear()
        background = Ui.rond(c, Ui.CARTE)
        fun item(text: String, icon: Int, run: () -> Unit) {
            val b = Ui.menu(c, text, icon, run).apply {
                background = Ui.onde(Ui.rond(c, Ui.CARTE), Ui.CARTE)
                compoundDrawablePadding = Ui.dp(c, 2)
            }
            tabs.add(b)
            addView(b, LinearLayout.LayoutParams(0, -2, 1f))
        }
        item("Contacts", R.drawable.ic_person) { showPage(false) }
        item("Appels", R.drawable.ic_history) {
            startActivityForResult(Intent(c, HistoryActivity::class.java), 6)
        }
        item("Clavier", R.drawable.ic_keypad) { showPage(true) }
        item("Messages", R.drawable.ic_message) {
            startActivityForResult(Intent(c, MessagesActivity::class.java), 7)
        }
        highlight(0)
    }

    private fun chooseTheme() {
        val names = Ui.MODELES.map { it.nom }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choisir un modèle")
            .setSingleChoiceItems(names, Ui.choisi(this)) { dialog, i ->
                Ui.choisir(this, i)
                dialog.dismiss()
                recreate()
            }.show()
    }

    // ---------- Modifier un contact ----------

    private fun editContact(c: Contact) {
        if (checkSelfPermission(Manifest.permission.WRITE_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_CONTACTS), 8)
            return toast("Autorisez la modification, puis refaites un appui long")
        }
        val sim = c.name.endsWith(" (SIM)")
        val oldName = c.name.removeSuffix(" (SIM)")
        val name = EditText(this).apply { setText(oldName); hint = "Nom" }
        val phone = EditText(this).apply {
            setText(c.number)
            hint = "Numéro"
            inputType = InputType.TYPE_CLASS_PHONE
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), 0, Ui.dp(this@MainActivity, 20), 0)
            addView(name)
            addView(phone)
        }
        AlertDialog.Builder(this).setTitle("Modifier le contact").setView(form)
            .setPositiveButton("Enregistrer") { _, _ ->
                val newName = name.text.toString().trim()
                val newNumber = phone.text.toString().trim()
                if (newName.isEmpty() || newNumber.isEmpty())
                    return@setPositiveButton toast("Nom et numéro obligatoires")
                val ok = try {
                    if (sim) updateSim(oldName, c.number, newName, newNumber)
                    else updatePhone(c, newName, newNumber)
                } catch (e: Exception) { false }
                if (!ok) return@setPositiveButton toast(
                    "Modification refusée par le téléphone. Utilisez l'application Contacts.")
                updateGroups(c.number, newName, newNumber)
                selected.remove(c)
                Names.clear()
                CallManager.names.remove(CallManager.key(c.number))
                loadContacts()
                updateButton()
                toast("Contact modifié")
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun updatePhone(c: Contact, name: String, number: String): Boolean {
        var dataId: String? = null
        var rawId: String? = null
        contentResolver.query(Phone.CONTENT_URI,
            arrayOf(Phone._ID, Phone.RAW_CONTACT_ID),
            Phone.NUMBER + " = ? AND " + Phone.DISPLAY_NAME + " = ?",
            arrayOf(c.number, c.name), null)?.use {
            if (it.moveToFirst()) { dataId = it.getString(0); rawId = it.getString(1) }
        }
        val id = dataId ?: return false
        val changed = contentResolver.update(Data.CONTENT_URI,
            ContentValues().apply { put(Phone.NUMBER, number) },
            Data._ID + " = ?", arrayOf(id))
        if (name == c.name) return changed > 0
        val values = ContentValues().apply {
            put(StructuredName.DISPLAY_NAME, name)
            putNull(StructuredName.GIVEN_NAME)
            putNull(StructuredName.FAMILY_NAME)
            putNull(StructuredName.MIDDLE_NAME)
            putNull(StructuredName.PREFIX)
            putNull(StructuredName.SUFFIX)
        }
        val renamed = contentResolver.update(Data.CONTENT_URI, values,
            Data.RAW_CONTACT_ID + " = ? AND " + Data.MIMETYPE + " = ?",
            arrayOf(rawId, StructuredName.CONTENT_ITEM_TYPE))
        return changed > 0 && renamed > 0
    }

    private fun updateSim(oldName: String, oldNumber: String, name: String, number: String) =
        contentResolver.update(Uri.parse("content://icc/adn"), ContentValues().apply {
            put("tag", oldName)
            put("number", oldNumber)
            put("newTag", name)
            put("newNumber", number)
        }, null, null) > 0

    private fun updateGroups(oldNumber: String, name: String, number: String) {
        prefs().all.forEach { (group, value) ->
            val json = JSONArray(value as String)
            for (i in 0 until json.length()) {
                val m = json.getJSONArray(i)
                if (CallManager.key(m.getString(1)) == CallManager.key(oldNumber))
                    m.put(0, name).put(1, number)
            }
            prefs().edit().putString(group, json.toString()).apply()
        }
    }

    private fun isDefaultDialer() =
        getSystemService(TelecomManager::class.java).defaultDialerPackage == packageName

    private fun askDefaultDialer() {
        if (isDefaultDialer()) return
        val i = if (Build.VERSION.SDK_INT >= 29)
            getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)
        else Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
            .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
        startActivityForResult(i, 2)
    }

    private fun loadContacts() {
        all.clear()
        val seen = HashSet<String>()
        contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
            null, null, Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")?.use {
            while (it.moveToNext()) {
                val name = it.getString(0) ?: continue
                val number = it.getString(1) ?: continue
                if (seen.add(CallManager.key(number))) all.add(Contact(name, number))
            }
        }
        loadSim(seen)
        all.sortBy { it.name.lowercase() }
        filter()
    }

    private fun loadSim(seen: HashSet<String>) {
        try {
            contentResolver.query(Uri.parse("content://icc/adn"), null, null, null, null)?.use {
                val n = it.getColumnIndex("name")
                val t = it.getColumnIndex("number")
                while (n >= 0 && t >= 0 && it.moveToNext()) {
                    val number = it.getString(t) ?: continue
                    if (seen.add(CallManager.key(number)))
                        all.add(Contact((it.getString(n) ?: number) + " (SIM)", number))
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Lecture de la carte SIM impossible", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- Groupes ----------

    private fun prefs() = getSharedPreferences("groupes", MODE_PRIVATE)

    private fun saveGroup() {
        if (selected.isEmpty()) return toast("Cochez d'abord des contacts")
        val name = EditText(this).apply { hint = "Nom du groupe" }
        AlertDialog.Builder(this).setTitle("Enregistrer le groupe").setView(name)
            .setPositiveButton("Enregistrer") { _, _ ->
                val key = name.text.toString().trim()
                if (key.isEmpty()) return@setPositiveButton toast("Nom obligatoire")
                val json = JSONArray()
                selected.forEach { json.put(JSONArray().put(it.name).put(it.number)) }
                prefs().edit().putString(key, json.toString()).apply()
                toast("Groupe enregistré")
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun showGroups() {
        val keys = prefs().all.keys.sorted().toTypedArray()
        if (keys.isEmpty()) return toast("Aucun groupe enregistré")
        AlertDialog.Builder(this).setTitle("Mes groupes")
            .setItems(keys) { _, i -> openGroup(keys[i]) }.show()
    }

    private fun openGroup(key: String) {
        AlertDialog.Builder(this).setTitle(key)
            .setPositiveButton("Sélectionner") { _, _ ->
                val json = JSONArray(prefs().getString(key, "[]"))
                selected.clear()
                for (i in 0 until json.length()) {
                    val c = json.getJSONArray(i)
                    selected.add(Contact(c.getString(0), c.getString(1)))
                }
                search.setText("")
                filter()
                updateButton()
            }
            .setNegativeButton("Supprimer") { _, _ -> prefs().edit().remove(key).apply() }
            .show()
    }

    // ---------- Messages ----------

    private fun writeMessage() {
        if (selected.isEmpty()) return toast("Cochez d'abord des contacts")
        val text = EditText(this).apply { hint = "Message (emojis acceptés)"; minLines = 3 }
        AlertDialog.Builder(this).setTitle("Message à ${selected.size} personne(s)").setView(text)
            .setPositiveButton("Envoyer SMS") { _, _ -> sendSms(text.text.toString()) }
            .setNeutralButton("Joindre une image") { _, _ ->
                pendingText = text.text.toString()
                startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 3)
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun sendSms(message: String) {
        if (message.isBlank()) return toast("Message vide")
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.SEND_SMS), 4)
            return toast("Autorisez les SMS puis renvoyez le message")
        }
        val sms = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java)
            else @Suppress("DEPRECATION") SmsManager.getDefault()
        var failed = 0
        selected.forEach {
            try {
                sms.sendMultipartTextMessage(it.number, null, sms.divideMessage(message), null, null)
            } catch (e: Exception) { failed++ }
        }
        toast("SMS transmis à l'envoi : ${selected.size - failed}, échecs : $failed")
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 6) {
            val n = data?.getStringExtra("numero") ?: return
            historyNumber(n)
            return
        }
        if (requestCode == 7) {
            val n = data?.getStringExtra("numero") ?: return
            showMessage(n, data.getStringExtra("texte") ?: "")
            return
        }
        val uri = data?.data
        if (requestCode != 3 || resultCode != RESULT_OK || uri == null) return
        val send = Intent(Intent.ACTION_SEND).setType("image/*")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, pendingText)
            .putExtra("sms_body", pendingText)
            .putExtra("address", selected.joinToString(";") { it.number })
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, "Envoyer l'image avec"))
    }

    // ---------- Historique et identification ----------

    private fun nameOf(number: String) =
        all.firstOrNull { CallManager.key(it.number) == CallManager.key(number) }?.name

    private fun historyNumber(n: String) {
        val contact = Contact(nameOf(n) ?: n, n)
        AlertDialog.Builder(this).setTitle(contact.name)
            .setPositiveButton("Appeler") { _, _ ->
                selected.clear()
                selected.add(contact)
                filter()
                updateButton()
                launchGroup()
            }
            .setNeutralButton("Identifier") { _, _ -> showIdentity(n) }
            .setNegativeButton("Fermer", null).show()
    }

    private fun showMessage(n: String, body: String) {
        val contact = Contact(nameOf(n) ?: n, n)
        fun choose() {
            selected.clear()
            selected.add(contact)
            filter()
            updateButton()
        }
        AlertDialog.Builder(this).setTitle(contact.name).setMessage(body)
            .setPositiveButton("Répondre") { _, _ -> choose(); writeMessage() }
            .setNeutralButton("Appeler") { _, _ -> choose(); launchGroup() }
            .setNegativeButton("Fermer", null).show()
    }

    private fun identify() {
        val input = EditText(this).apply {
            hint = "Numéro à identifier"
            inputType = InputType.TYPE_CLASS_PHONE
        }
        AlertDialog.Builder(this).setTitle("Identifier un numéro").setView(input)
            .setPositiveButton("Chercher") { _, _ ->
                val n = input.text.toString().filter { it.isDigit() || it == '+' }
                if (n.length < 8) toast("Numéro trop court") else showIdentity(n)
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun showIdentity(n: String) {
        val name = nameOf(n)
        val message = if (name != null) "$n\nEnregistré sous : $name"
            else "$n\nAbsent de vos contacts et de la carte SIM. WhatsApp peut afficher " +
                "le nom que la personne a choisi."
        val digits = n.filter { it.isDigit() }
        // Numéros ivoiriens à 10 chiffres : ajout de l'indicatif 225.
        val international = when {
            n.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            digits.length == 10 -> "225$digits"
            else -> digits
        }
        fun open(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        AlertDialog.Builder(this).setTitle(name ?: "Numéro inconnu").setMessage(message)
            .setPositiveButton("Voir sur WhatsApp") { _, _ -> open("https://wa.me/$international") }
            .setNeutralButton("Chercher sur le web") { _, _ ->
                open("https://www.google.com/search?q=%2B$international")
            }
            .setNegativeButton("Fermer", null).show()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    private fun filter() {
        val q = search.text.toString().trim()
        shown.clear()
        shown.addAll(all.filter {
            it.name.contains(q, true) || it.number.replace(" ", "").contains(q)
        })
        adapter.notifyDataSetChanged()
    }

    private fun updateButton() {
        callButton.text = if (selected.isEmpty()) "Cochez des contacts"
            else "Appeler ${selected.size} personne(s)"
        callButton.isEnabled = selected.isNotEmpty()
        callButton.alpha = if (selected.isEmpty()) 0.5f else 1f
    }

    private fun launchGroup() {
        if (!isDefaultDialer()) { askDefaultDialer(); return }
        if (selected.size > 5) Toast.makeText(this,
            "Plus de 5 personnes : l'opérateur risque de refuser la fusion",
            Toast.LENGTH_LONG).show()
        selected.forEach { CallManager.names[CallManager.key(it.number)] = it.name }
        // Un appel est déjà en cours : on revient à son écran au lieu d'en lancer un second.
        if (CallManager.busy) {
            startActivity(Intent(this, CallActivity::class.java))
            return
        }
        chooseSim {
            CallManager.startGroup(this, selected.map { it.number })
            startActivity(Intent(this, CallActivity::class.java))
            // L'appel est lancé : on décoche pour le prochain.
            selected.clear()
            filter()
            updateButton()
        }
    }

    private fun chooseSim(then: () -> Unit) {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), 5)
            return toast("Autorisez l'accès au téléphone, puis touchez Appeler")
        }
        val telecom = getSystemService(TelecomManager::class.java)
        val sims = telecom.callCapablePhoneAccounts
        if (sims.size < 2) {
            CallManager.sim = sims.firstOrNull()
            return then()
        }
        val labels = sims.mapIndexed { i, s ->
            "SIM ${i + 1} : ${telecom.getPhoneAccount(s)?.label ?: ""}"
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Appeler avec quelle SIM ?")
            .setItems(labels) { _, i -> CallManager.sim = sims[i]; then() }.show()
    }
}
