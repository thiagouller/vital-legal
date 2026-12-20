package dev.vital.umapalavra

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * A barra que fica entre o campo de texto e as teclas.
 *
 * Num teclado comum é onde ficam as sugestões de palavra. Aqui ela mostra a
 * frase em inglês, acende uma palavra só e oferece o português dela ao lado.
 */
@SuppressLint("ViewConstructor")
class SuggestionStrip(context: Context, private val listener: Listener) : LinearLayout(context) {

    interface Listener {
        fun onHeart()
        fun onPillTapped()
        fun onToggleTranslation()
    }

    private val scroller: HorizontalScrollView
    private val english: TextView
    private val pill: TextView
    private val heart: ImageView
    private val badge: TextView
    private val toggle: ImageView

    private var saved = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(ContextCompat.getColor(context, R.color.strip_background))
        setPadding(dp(10), dp(8), dp(10), dp(8))

        english = TextView(context).apply {
            setTextColor(ContextCompat.getColor(context, R.color.strip_text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            includeFontPadding = false
        }

        scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            addView(english)
        }
        addView(scroller)

        pill = TextView(context).apply {
            setBackgroundResource(R.drawable.pill)
            setTextColor(ContextCompat.getColor(context, R.color.strip_text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(6), dp(14), dp(7))
            visibility = View.GONE
            setOnClickListener { listener.onPillTapped() }
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(8)
            }
        }
        addView(pill)

        heart = ImageView(context).apply {
            setImageResource(R.drawable.ic_heart)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setBackgroundResource(R.drawable.circle_pill)
            setPadding(dp(7), dp(7), dp(7), dp(7))
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.strip_text))
            contentDescription = context.getString(R.string.cd_heart)
            isClickable = true
            setOnClickListener { listener.onHeart() }
        }

        badge = TextView(context).apply {
            setBackgroundResource(R.drawable.circle_accent)
            setTextColor(ContextCompat.getColor(context, R.color.accent_text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = dp(16)
            setPadding(dp(3), dp(1), dp(3), dp(1))
            visibility = View.GONE
        }

        val heartWrap = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(36), dp(36)).apply { marginStart = dp(8) }
            addView(heart, FrameLayout.LayoutParams(dp(36), dp(36)))
            addView(
                badge,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.END
                )
            )
            clipChildren = false
            clipToPadding = false
        }
        addView(heartWrap)

        toggle = ImageView(context).apply {
            setImageResource(R.drawable.ic_translate)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setBackgroundResource(R.drawable.circle_accent)
            setPadding(dp(7), dp(7), dp(7), dp(7))
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.accent_text))
            contentDescription = context.getString(R.string.cd_toggle)
            isClickable = true
            setOnClickListener { listener.onToggleTranslation() }
            layoutParams = LayoutParams(dp(36), dp(36)).apply { marginStart = dp(8) }
        }
        addView(toggle)

        clipChildren = false
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    /** Texto apagado, sem palavra nenhuma: o estado em que a barra passa a maior parte do tempo. */
    fun showHint(message: String) {
        english.text = message
        english.alpha = 0.6f
        english.setTypeface(Typeface.DEFAULT, Typeface.NORMAL)
        english.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        pill.visibility = View.GONE
        setSaved(false)
    }

    /**
     * @param sentence a frase inteira em inglês
     * @param highlight onde está a palavra escolhida, ou null para não acender nenhuma
     * @param portuguese a palavra em português que vai no balão branco
     */
    fun showTranslation(sentence: String, highlight: IntRange?, portuguese: String?) {
        english.alpha = 1f
        english.setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
        english.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)

        if (highlight != null && highlight.first >= 0 && highlight.last < sentence.length) {
            val span = SpannableString(sentence)
            span.setSpan(
                DottedUnderlineSpan(
                    ContextCompat.getColor(context, R.color.accent),
                    dp(2).toFloat() / 2f,
                    dp(4).toFloat(),
                    dp(6).toFloat()
                ),
                highlight.first,
                highlight.last + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            english.text = span
        } else {
            english.text = sentence
        }

        if (portuguese.isNullOrBlank()) {
            pill.visibility = View.GONE
        } else {
            pill.text = portuguese
            pill.visibility = View.VISIBLE
        }

        // Um teclado de verdade mantém o fim da linha à vista enquanto se digita.
        scroller.post { scroller.fullScroll(View.FOCUS_RIGHT) }
    }

    fun setSaved(value: Boolean) {
        saved = value
        heart.setImageResource(if (value) R.drawable.ic_heart_filled else R.drawable.ic_heart)
        heart.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(context, if (value) R.color.accent else R.color.strip_text)
        )
    }

    fun setCount(n: Int) {
        if (n <= 0) {
            badge.visibility = View.GONE
        } else {
            badge.text = if (n > 99) "99+" else n.toString()
            badge.visibility = View.VISIBLE
        }
    }

    fun setTranslationOn(on: Boolean) {
        toggle.setBackgroundResource(if (on) R.drawable.circle_accent else R.drawable.circle_pill)
        toggle.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(context, if (on) R.color.accent_text else R.color.strip_text)
        )
        pill.visibility = if (on) pill.visibility else View.GONE
    }
}
