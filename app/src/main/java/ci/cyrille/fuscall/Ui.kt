package ci.cyrille.fuscall

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.TextView

object Ui {
    val FOND = Color.parseColor("#F6F7F8")
    val CARTE = Color.WHITE
    val BOUTON = Color.parseColor("#E8EAED")
    val ENCRE = Color.parseColor("#111827")
    val GRIS = Color.parseColor("#5F6672")
    val VERT = Color.parseColor("#0F7B55")
    val ROUGE = Color.parseColor("#C62828")
    val ORANGE = Color.parseColor("#B45309")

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
        setTextColor(if (color == VERT || color == ROUGE) Color.WHITE else ENCRE)
        background = rond(c, color)
        stateListAnimator = null
        minHeight = dp(c, 56)
        setPadding(dp(c, 6), dp(c, 8), dp(c, 6), dp(c, 8))
        setOnClickListener { action() }
    }
}
