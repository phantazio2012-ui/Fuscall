package ci.cyrille.fuscall

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView

object Ui {
    val FOND = Color.parseColor("#0B1426")
    val CARTE = Color.parseColor("#15223D")
    val BOUTON = Color.parseColor("#1E2E52")
    val ENCRE = Color.parseColor("#F3F6FC")
    val GRIS = Color.parseColor("#93A1BD")
    val VERT = Color.parseColor("#17A673")
    val ROUGE = Color.parseColor("#E5484D")
    val ORANGE = Color.parseColor("#F5B547")

    val BLEU = Color.parseColor("#2F6BFF")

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
            setCompoundDrawables(null, icone(c, res, Color.WHITE, 18), null, null)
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
        setTextColor(Color.WHITE)
        background = rond(c, color)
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
                background = cercle(color)
                setImageDrawable(icone(c, res, Color.WHITE, 26))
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

    fun avatar(c: Context, name: String, taille: Int) =
        texte(c, initiales(name), taille / 2.8f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = cercle(BOUTON).apply { setStroke(dp(c, 3), BLEU) }
            layoutParams = LinearLayout.LayoutParams(dp(c, taille), dp(c, taille))
        }

    /** Clavier 3 x 4 ; un appui long sur 0 écrit « + ». */
    fun clavier(c: Context, touche: (Char) -> Unit) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        listOf("123", "456", "789", "*0#").forEach { ligne ->
            val row = LinearLayout(c).apply { gravity = Gravity.CENTER }
            ligne.forEach { k ->
                row.addView(texte(c, k.toString(), 26f).apply {
                    gravity = Gravity.CENTER
                    background = rond(c, BOUTON)
                    isClickable = true
                    setOnClickListener { touche(k) }
                    if (k == '0') setOnLongClickListener { touche('+'); true }
                }, LinearLayout.LayoutParams(dp(c, 84), dp(c, 58)).apply {
                    setMargins(dp(c, 7), dp(c, 5), dp(c, 7), dp(c, 5))
                })
            }
            addView(row)
        }
    }
}
