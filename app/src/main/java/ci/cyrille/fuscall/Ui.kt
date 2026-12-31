package ci.cyrille.fuscall

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.TextView

object Ui {
    val FOND = Color.parseColor("#0D47A1")
    val CARTE = Color.parseColor("#1558B8")
    val BOUTON = Color.parseColor("#2A6FD6")
    val VERT = Color.parseColor("#2E9E4F")
    val ROUGE = Color.parseColor("#D32F2F")
    val JAUNE = Color.parseColor("#FFCA28")
    val PALE = Color.parseColor("#BBD3F5")

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun rond(c: Context, color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(c, 14).toFloat()
    }

    fun texte(c: Context, t: String, size: Float, color: Int = Color.WHITE) = TextView(c).apply {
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
}
