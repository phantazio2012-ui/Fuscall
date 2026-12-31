package ci.cyrille.fuscall

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Cherche la dernière version publiée sur GitHub et propose de l'installer. */
object Updater {
    const val ACTION_STATUS = "ci.cyrille.fuscall.INSTALL_STATUS"
    private const val LATEST =
        "https://api.github.com/repos/phantazio2012-ui/Fuscall/releases/latest"

    @Suppress("DEPRECATION")
    private fun installed(a: Activity): Long {
        val info = a.packageManager.getPackageInfo(a.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
    }

    fun check(a: Activity) = thread {
        try {
            val release = JSONObject(open(LATEST).inputStream.bufferedReader().use { it.readText() })
            val version = release.getString("tag_name").removePrefix("v").toLong()
            val apk = release.getJSONArray("assets").getJSONObject(0)
                .getString("browser_download_url")
            if (version <= installed(a)) return@thread
            a.runOnUiThread {
                if (a.isFinishing) return@runOnUiThread
                AlertDialog.Builder(a).setTitle("Mise à jour disponible")
                    .setMessage("Une nouvelle version de Fuscall est prête.")
                    .setPositiveButton("Installer") { _, _ -> install(a, apk) }
                    .setNegativeButton("Plus tard", null).show()
            }
        } catch (e: Exception) {
            // Pas d'Internet ou aucune version publiée : on réessaiera au prochain lancement.
        }
    }

    private fun toast(a: Activity, m: String) =
        a.runOnUiThread { Toast.makeText(a, m, Toast.LENGTH_LONG).show() }

    private fun install(a: Activity, url: String) {
        if (!a.packageManager.canRequestPackageInstalls()) {
            toast(a, "Autorisez Fuscall à installer des applications, puis rouvrez-la")
            a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + a.packageName)))
            return
        }
        toast(a, "Téléchargement…")
        thread {
            try {
                val installer = a.packageManager.packageInstaller
                val id = installer.createSession(PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL))
                installer.openSession(id).use { session ->
                    session.openWrite("fuscall.apk", 0, -1).use { out ->
                        open(url).inputStream.use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    val intent = Intent(a, MainActivity::class.java).setAction(ACTION_STATUS)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    session.commit(PendingIntent.getActivity(a, id, intent, flags).intentSender)
                }
            } catch (e: Exception) {
                toast(a, "Échec de la mise à jour : ${e.message}")
            }
        }
    }

    /** Android demande une confirmation avant d'installer. */
    @Suppress("DEPRECATION")
    fun onStatus(a: Activity, i: Intent) {
        val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION)
            i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { a.startActivity(it) }
        else if (status != PackageInstaller.STATUS_SUCCESS)
            toast(a, "Mise à jour non installée")
    }
}
