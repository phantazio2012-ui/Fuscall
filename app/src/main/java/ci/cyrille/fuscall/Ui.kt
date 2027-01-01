package ci.cyrille.fuscall

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.widget.ImageView
import android.text.TextUtils
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView

object Ui {
    /** Modèles d'affichage proposés à l'utilisateur. */
    class Modele(val nom: String, val clair: Boolean, val touchesContour: Boolean, vararg c: String) {
        val couleurs = c.map { Color.parseColor(it) }
    }

    //            fond       carte      bouton     texte      gris       accent
    val MODELES = listOf(
        Modele("Nuit", false, false, "#0B1426", "#15223D", "#1E2E52", "#F3F6FC", "#93A1BD", "#2F6BFF"),
        Modele("Royal", false, false, "#0C1166", "#1A2185", "#2933A6", "#FFFFFF", "#AEB6EA", "#10A9C9"),
        Modele("Graphite", false, true, "#1F2023", "#2B2D31", "#3A3D43", "#F5F5F6", "#A2A6AD", "#1C93CC"),
        Modele("Clair", true, false, "#F4F8FB", "#FFFFFF", "#E2EDF7", "#17202B", "#5F6B7A", "#1185C4"))

    var FOND = 0
    var CARTE = 0
    var BOUTON = 0
    var ENCRE = 0
    var GRIS = 0
    var BLEU = 0
    var contour = false
    val VERT = Color.parseColor("#149464")
    val ROUGE = Color.parseColor("#D93A40")
    var ORANGE = 0

    private fun prefs(c: Context) = c.getSharedPreferences("apparence", Context.MODE_PRIVATE)

    fun choisi(c: Context) = prefs(c).getInt("modele", 0).coerceIn(0, MODELES.size - 1)

    fun choisir(c: Context, i: Int) = prefs(c).edit().putInt("modele", i).apply()

    /** À appeler avant super.onCreate dans chaque écran. */
    fun appliquer(a: Activity) {
        val m = MODELES[choisi(a)]
        FOND = m.couleurs[0]; CARTE = m.couleurs[1]; BOUTON = m.couleurs[2]
        ENCRE = m.couleurs[3]; GRIS = m.couleurs[4]; BLEU = m.couleurs[5]
        contour = m.touchesContour
        ORANGE = Color.parseColor(if (m.clair) "#9A5B00" else "#F5B547")
        a.setTheme(if (m.clair) R.style.FuscallClair else R.style.Fuscall)
        a.window.statusBarColor = FOND
        a.window.navigationBarColor = FOND
    }

    /** Texte lisible sur un fond donné. */
    fun sur(color: Int) = if (color == BOUTON || color == CARTE) ENCRE else Color.WHITE

    fun icone(c: Context, res: Int, color: Int, taille: Int = 22) =
        c.getDrawable(res)!!.mutate().apply {
            setTint(color)
            setBounds(0, 0, dp(c, taille), dp(c, taille))
        }

    /** Icône à gauche du texte. */
    fun avecIcone(v: TextView, res: Int, color: Int = v.currentTextColor) {
        v.setCompoundDrawables(icone(v.context, res, color), null, null, null)
        v.compoundDrawablePadding = dp(v.context, 8)
    }

    /** Petit bouton de menu bleu : icône au-dessus du texte. */
    fun menu(c: Context, t: String, res: Int, action: () -> Unit) =
        bouton(c, t, BLEU, action).apply {
            textSize = 11f
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(c, 2), dp(c, 6), dp(c, 2), dp(c, 4))
            setCompoundDrawables(null, icone(c, res, sur(BLEU), 18), null, null)
        }

    /** Dégradé discret derrière chaque écran. */
    fun fond() = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(
        melange(FOND, BLEU, 0.16f), FOND, FOND))

    fun melange(a: Int, b: Int, part: Float) = Color.rgb(
        (Color.red(a) * (1 - part) + Color.red(b) * part).toInt(),
        (Color.green(a) * (1 - part) + Color.green(b) * part).toInt(),
        (Color.blue(a) * (1 - part) + Color.blue(b) * part).toInt())

    /** Effet visuel quand on touche un élément. */
    fun onde(fond: GradientDrawable, color: Int) = RippleDrawable(
        ColorStateList.valueOf(melange(color, Color.GRAY, 0.6f)), fond, null)

    /** Ligne en carte : initiales, titre, détail et repère à droite. */
    fun ligne(c: Context, nom: String, detail: String, repere: String, couleur: Int,
              choisi: Boolean = false, photo: Uri? = null): View {
        val p = dp(c, 12)
        val carte = LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(p, p, p, p)
            background = rond(c, if (choisi) melange(CARTE, BLEU, 0.22f) else CARTE).apply {
                if (choisi) setStroke(dp(c, 2), BLEU)
            }
        }
        carte.addView(avatar(c, nom, 44, photo))
        val textes = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(p, 0, p, 0)
        }
        textes.addView(texte(c, nom, 16f).apply {
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        textes.addView(texte(c, detail, 13f, GRIS).apply { maxLines = 2 })
        carte.addView(textes, LinearLayout.LayoutParams(0, -2, 1f))
        carte.addView(texte(c, repere, if (repere.length <= 1) 22f else 12f, couleur))
        // Marge autour de la carte, à l'intérieur de la liste.
        return FrameLayout(c).apply {
            setPadding(0, dp(c, 4), 0, dp(c, 4))
            addView(carte)
        }
    }

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun rond(c: Context, color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(c, 14).toFloat()
    }

    fun texte(c: Context, t: String, size: Float, color: Int = ENCRE) = TextView(c).apply {
        text = t
        textSize = size
        setTextColor(color)
    }

    fun bouton(c: Context, t: String, color: Int = BOUTON, action: () -> Unit) = Button(c).apply {
        text = t
        isAllCaps = false
        textSize = 15f
        setTextColor(sur(color))
        background = onde(rond(c, color), color)
        stateListAnimator = null
        minHeight = dp(c, 56)
        setPadding(dp(c, 6), dp(c, 8), dp(c, 6), dp(c, 8))
        setOnClickListener { action() }
    }

    fun cercle(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    /** Bouton rond avec une icône et une légende dessous. */
    fun rondAction(c: Context, legende: String, res: Int, color: Int, action: () -> Unit) =
        LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(ImageButton(c).apply {
                background = onde(cercle(color), color)
                setImageDrawable(icone(c, res, sur(color), 26))
                contentDescription = legende
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(dp(c, 64), dp(c, 64)))
            addView(texte(c, legende, 12f, GRIS).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(c, 6), 0, 0)
            })
        }

    fun initiales(name: String): String {
        val letters = name.split(" ").filter { it.firstOrNull()?.isLetter() == true }
            .take(2).joinToString("") { it.take(1).uppercase() }
        return letters.ifEmpty { "#" }
    }

    /** Photo ronde du contact, ou ses initiales s'il n'en a pas. */
    fun avatar(c: Context, name: String, taille: Int, photo: Uri? = null): View {
        val size = LinearLayout.LayoutParams(dp(c, taille), dp(c, taille))
        if (photo != null) return ImageView(c).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = cercle(BOUTON)
            clipToOutline = true
            setImageURI(photo)
            layoutParams = size
        }
        return texte(c, initiales(name), taille / 2.8f).apply {
            gravity = Gravity.CENTER
            background = cercle(BOUTON).apply { setStroke(dp(c, 3), BLEU) }
            layoutParams = size
        }
    }

    /** Clavier 3 x 4 ; un appui long sur 0 écrit « + ». */
    fun clavier(c: Context, touche: (Char) -> Unit) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        listOf("123", "456", "789", "*0#").forEach { ligne ->
            val row = LinearLayout(c).apply { gravity = Gravity.CENTER }
            ligne.forEach { k ->
                row.addView(texte(c, k.toString(), 26f).apply {
                    gravity = Gravity.CENTER
                    background = if (contour) cercle(Color.TRANSPARENT)
                        .apply { setStroke(dp(c, 1), GRIS) } else rond(c, BOUTON)
                    isClickable = true
                    setOnClickListener { touche(k) }
                    if (k == '0') setOnLongClickListener { touche('+'); true }
                }, LinearLayout.LayoutParams(dp(c, if (contour) 58 else 84), dp(c, 58)).apply {
                    val h = dp(c, if (contour) 20 else 7)
                    setMargins(h, dp(c, 5), h, dp(c, 5))
                })
            }
            addView(row)
        }
    }
}
