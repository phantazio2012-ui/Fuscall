package ci.cyrille.fuscall

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import org.json.JSONArray
import java.io.ByteArrayOutputStream

/** Profil d'un contact : photo, nom, numéro, e-mail, société, note, suppression. */
class ProfileActivity : Activity() {
    private var sim = false
    private var oldName = ""
    private var oldNumber = ""
    private var phoneId: String? = null
    private var rawId: String? = null
    private var lookup: String? = null
    private var photoBytes: ByteArray? = null
    private lateinit var photoBox: FrameLayout

    /** Un champ facultatif et la ligne du répertoire qui le contient. */
    private class Champ(val type: String, val colonne: String, val saisie: EditText) {
        var id: String? = null
        var avant = ""
    }

    private lateinit var name: EditText
    private lateinit var phone: EditText
    private var champs = listOf<Champ>()

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.appliquer(this)
        super.onCreate(savedInstanceState)
        val label = intent.getStringExtra("nom") ?: ""
        sim = label.endsWith(" (SIM)")
        oldName = label.removeSuffix(" (SIM)")
        oldNumber = intent.getStringExtra("numero") ?: ""

        val pad = Ui.dp(this, 16)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun field(hint: String, value: String, type: Int) = EditText(this).apply {
            this.hint = hint
            setText(value)
            inputType = type
            setTextColor(Ui.ENCRE)
            setHintTextColor(Ui.GRIS)
            background = Ui.rond(this@ProfileActivity, Ui.CARTE)
            setPadding(pad, pad, pad, pad)
            form.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = pad / 2 })
        }
        photoBox = FrameLayout(this)
        form.addView(photoBox, LinearLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        showPhoto(Names.photo(this, oldNumber))
        if (!sim) form.addView(Ui.bouton(this, "Choisir une photo", Ui.BOUTON) {
            startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 1)
        }, LinearLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = pad / 2
        })

        val text = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        name = field("Nom", oldName, text)
        phone = field("Numéro", oldNumber, InputType.TYPE_CLASS_PHONE)
        if (!sim) {
            findRows(label)
            champs = listOf(
                Champ(Email.CONTENT_ITEM_TYPE, Email.ADDRESS, field("E-mail", "",
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)),
                Champ(Organization.CONTENT_ITEM_TYPE, Organization.COMPANY,
                    field("Société", "", text)),
                Champ(Note.CONTENT_ITEM_TYPE, Note.NOTE, field("Note", "",
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)))
            champs.forEach { load(it) }
        }
        form.addView(Ui.bouton(this, "Enregistrer", Ui.VERT) { save() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = pad })
        form.addView(Ui.bouton(this, "Supprimer le contact", Ui.ROUGE) { confirmDelete() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = pad / 2 })
        setContentView(ScrollView(this).apply {
            background = Ui.fond()
            isFillViewport = true
            addView(form)
        })
    }

    private fun showPhoto(uri: Uri?) {
        photoBox.removeAllViews()
        photoBox.addView(Ui.avatar(this, oldName, 112, uri))
    }

    private fun findRows(label: String) {
        contentResolver.query(Phone.CONTENT_URI,
            arrayOf(Phone._ID, Phone.RAW_CONTACT_ID, Phone.LOOKUP_KEY),
            Phone.NUMBER + " = ? AND " + Phone.DISPLAY_NAME + " = ?",
            arrayOf(oldNumber, label), null)?.use {
            if (it.moveToFirst()) {
                phoneId = it.getString(0)
                rawId = it.getString(1)
                lookup = it.getString(2)
            }
        }
    }

    private fun load(c: Champ) {
        val raw = rawId ?: return
        contentResolver.query(Data.CONTENT_URI, arrayOf(Data._ID, c.colonne),
            Data.RAW_CONTACT_ID + " = ? AND " + Data.MIMETYPE + " = ?",
            arrayOf(raw, c.type), null)?.use {
            if (it.moveToFirst()) {
                c.id = it.getString(0)
                c.avant = it.getString(1) ?: ""
                c.saisie.setText(c.avant)
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (requestCode != 1 || resultCode != RESULT_OK || uri == null) return
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply {
                inSampleSize = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > 1440)
                    inSampleSize *= 2
            }
            val big = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return toast("Image illisible")
            // Recadrage carré au centre, puis réduction.
            val side = minOf(big.width, big.height)
            val square = Bitmap.createBitmap(big, (big.width - side) / 2,
                (big.height - side) / 2, side, side)
            val small = Bitmap.createScaledBitmap(square, 720, 720, true)
            val out = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 85, out)
            photoBytes = out.toByteArray()
            showPhoto(uri)
        } catch (e: Exception) {
            toast("Image illisible")
        }
    }

    private fun save() {
        val newName = name.text.toString().trim()
        val newNumber = phone.text.toString().trim()
        if (newName.isEmpty() || newNumber.isEmpty()) return toast("Nom et numéro obligatoires")
        val ok = try {
            if (sim) updateSim(newName, newNumber) else updatePhone(newName, newNumber)
        } catch (e: Exception) { false }
        if (!ok) return toast("Modification refusée. Utilisez l'application Contacts.")
        updateGroups(newName, newNumber)
        toast("Contact enregistré")
        done()
    }

    private fun updatePhone(newName: String, newNumber: String): Boolean {
        val id = phoneId ?: return false
        val raw = rawId ?: return false
        if (newNumber != oldNumber && contentResolver.update(Data.CONTENT_URI,
                ContentValues().apply { put(Phone.NUMBER, newNumber) },
                Data._ID + " = ?", arrayOf(id)) == 0) return false
        if (newName != oldName) {
            val values = ContentValues().apply {
                put(StructuredName.DISPLAY_NAME, newName)
                putNull(StructuredName.GIVEN_NAME)
                putNull(StructuredName.FAMILY_NAME)
                putNull(StructuredName.MIDDLE_NAME)
                putNull(StructuredName.PREFIX)
                putNull(StructuredName.SUFFIX)
            }
            if (contentResolver.update(Data.CONTENT_URI, values,
                    Data.RAW_CONTACT_ID + " = ? AND " + Data.MIMETYPE + " = ?",
                    arrayOf(raw, StructuredName.CONTENT_ITEM_TYPE)) == 0) return false
        }
        // On n'écrit que les champs réellement modifiés.
        champs.forEach { c ->
            val value = c.saisie.text.toString().trim()
            val rowId = c.id
            if (value == c.avant) return@forEach
            val values = ContentValues().apply { put(c.colonne, value) }
            if (rowId == null) insert(raw, c.type, values)
            else if (value.isEmpty())
                contentResolver.delete(Data.CONTENT_URI, Data._ID + " = ?", arrayOf(rowId))
            else contentResolver.update(Data.CONTENT_URI, values, Data._ID + " = ?",
                arrayOf(rowId))
        }
        photoBytes?.let { savePhoto(raw, it) }
        return true
    }

    private fun insert(raw: String, type: String, values: ContentValues) {
        values.put(Data.RAW_CONTACT_ID, raw)
        values.put(Data.MIMETYPE, type)
        contentResolver.insert(Data.CONTENT_URI, values)
    }

    private fun savePhoto(raw: String, bytes: ByteArray) {
        val values = ContentValues().apply {
            put(Photo.PHOTO, bytes)
            put(Data.IS_SUPER_PRIMARY, 1)
        }
        val changed = contentResolver.update(Data.CONTENT_URI, values,
            Data.RAW_CONTACT_ID + " = ? AND " + Data.MIMETYPE + " = ?",
            arrayOf(raw, Photo.CONTENT_ITEM_TYPE))
        if (changed == 0) insert(raw, Photo.CONTENT_ITEM_TYPE, values)
    }

    private fun updateSim(newName: String, newNumber: String) =
        contentResolver.update(Uri.parse("content://icc/adn"), ContentValues().apply {
            put("tag", oldName)
            put("number", oldNumber)
            put("newTag", newName)
            put("newNumber", newNumber)
        }, null, null) > 0

    private fun updateGroups(newName: String, newNumber: String) {
        val prefs = getSharedPreferences("groupes", MODE_PRIVATE)
        prefs.all.forEach { (group, value) ->
            val json = JSONArray(value as String)
            for (i in 0 until json.length()) {
                val m = json.getJSONArray(i)
                if (CallManager.key(m.getString(1)) == CallManager.key(oldNumber))
                    m.put(0, newName).put(1, newNumber)
            }
            prefs.edit().putString(group, json.toString()).apply()
        }
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this).setTitle("Supprimer $oldName ?")
            .setMessage("Le contact sera effacé du téléphone et des comptes synchronisés " +
                "(Google, par exemple).")
            .setPositiveButton("Supprimer") { _, _ -> delete() }
            .setNegativeButton("Annuler", null).show()
    }

    private fun delete() {
        val ok = try {
            if (sim) {
                val tag = oldName.replace("'", "")
                contentResolver.delete(Uri.parse("content://icc/adn"),
                    "tag='$tag' AND number='$oldNumber'", null) > 0
            } else lookup?.let {
                contentResolver.delete(
                    Uri.withAppendedPath(Contacts.CONTENT_LOOKUP_URI, it), null, null) > 0
            } ?: false
        } catch (e: Exception) { false }
        if (!ok) return toast("Suppression refusée. Utilisez l'application Contacts.")
        toast("Contact supprimé")
        done()
    }

    private fun done() {
        Names.clear()
        CallManager.names.remove(CallManager.key(oldNumber))
        setResult(RESULT_OK)
        finish()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()
}
