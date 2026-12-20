package dev.vital.umapalavra

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.util.Locale

/** O que uma tecla faz quando encostam nela. */
private enum class Act { CHAR, SHIFT, BACKSPACE, ENTER, SPACE, TO_SYMBOLS, TO_LETTERS, TO_ACCENTS, NEXT_IME }

private data class KeySpec(
    val text: String? = null,
    val label: String? = null,
    val icon: Int = 0,
    val act: Act = Act.CHAR,
    val weight: Float = 1f,
    val alt: Boolean = false
)

private enum class Layer { LETTERS, SYMBOLS, ACCENTS }

private enum class ShiftState { OFF, ON, LOCKED }

/**
 * O teclado desenhado à mão, em LinearLayouts.
 *
 * O KeyboardView antigo do Android está obsoleto desde a API 29 e nunca
 * deu conta de uma barra de sugestão feita sob medida, então as teclas são
 * views comuns com peso de layout.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val listener: Listener) : LinearLayout(context) {

    interface Listener {
        fun onChar(text: String)
        fun onBackspace()
        fun onEnter()
        fun onNextIme()
    }

    private var layer = Layer.LETTERS
    private var shift = ShiftState.ON
    private val handler = Handler(Looper.getMainLooper())
    private var repeater: Runnable? = null
    private var lastShiftTap = 0L

    private val letterRows: List<List<KeySpec>> = listOf(
        "qwertyuiop".map { KeySpec(it.toString()) },
        "asdfghjklç".map { KeySpec(it.toString()) },
        listOf(KeySpec(icon = R.drawable.ic_shift, act = Act.SHIFT, weight = 1.5f, alt = true)) +
            "zxcvbnm".map { KeySpec(it.toString()) } +
            listOf(KeySpec(icon = R.drawable.ic_backspace, act = Act.BACKSPACE, weight = 1.5f, alt = true)),
        listOf(
            KeySpec(label = "?123", act = Act.TO_SYMBOLS, weight = 1.3f, alt = true),
            KeySpec(label = "áê", act = Act.TO_ACCENTS, weight = 1.1f, alt = true),
            KeySpec(text = ",", weight = 1f),
            KeySpec(text = " ", label = "espaço", act = Act.SPACE, weight = 4.2f),
            KeySpec(text = ".", weight = 1f),
            KeySpec(icon = R.drawable.ic_enter, act = Act.ENTER, weight = 1.4f, alt = true)
        )
    )

    private val symbolRows: List<List<KeySpec>> = listOf(
        "1234567890".map { KeySpec(it.toString()) },
        listOf("@", "#", "R$", "%", "&", "*", "-", "+", "(", ")").map { KeySpec(it) },
        listOf(KeySpec(label = "áê", act = Act.TO_ACCENTS, weight = 1.5f, alt = true)) +
            listOf("!", "\"", "'", ":", ";", "/", "?").map { KeySpec(it) } +
            listOf(KeySpec(icon = R.drawable.ic_backspace, act = Act.BACKSPACE, weight = 1.5f, alt = true)),
        listOf(
            KeySpec(label = "ABC", act = Act.TO_LETTERS, weight = 1.3f, alt = true),
            KeySpec(text = ",", weight = 1f),
            KeySpec(text = " ", label = "espaço", act = Act.SPACE, weight = 5f),
            KeySpec(text = ".", weight = 1f),
            KeySpec(icon = R.drawable.ic_enter, act = Act.ENTER, weight = 1.4f, alt = true)
        )
    )

    private val accentRows: List<List<KeySpec>> = listOf(
        listOf("á", "à", "â", "ã", "é", "ê", "í", "ó", "ô", "õ").map { KeySpec(it) },
        listOf("ú", "ü", "ñ", "ç", "º", "ª", "—", "…", "«", "»").map { KeySpec(it) },
        listOf(KeySpec(icon = R.drawable.ic_shift, act = Act.SHIFT, weight = 1.5f, alt = true)) +
            listOf("¿", "¡", "€", "£", "¢", "§", "°").map { KeySpec(it) } +
            listOf(KeySpec(icon = R.drawable.ic_backspace, act = Act.BACKSPACE, weight = 1.5f, alt = true)),
        listOf(
            KeySpec(label = "ABC", act = Act.TO_LETTERS, weight = 1.3f, alt = true),
            KeySpec(text = ",", weight = 1f),
            KeySpec(text = " ", label = "espaço", act = Act.SPACE, weight = 5f),
            KeySpec(text = ".", weight = 1f),
            KeySpec(icon = R.drawable.ic_enter, act = Act.ENTER, weight = 1.4f, alt = true)
        )
    )

    init {
        orientation = VERTICAL
        setBackgroundColor(ContextCompat.getColor(context, R.color.kb_background))
        setPadding(dp(3), dp(4), dp(3), dp(8))
        build()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun rows(): List<List<KeySpec>> = when (layer) {
        Layer.LETTERS -> letterRows
        Layer.SYMBOLS -> symbolRows
        Layer.ACCENTS -> accentRows
    }

    private fun build() {
        removeAllViews()
        rows().forEach { row ->
            val line = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            }
            row.forEach { spec -> line.addView(keyView(spec)) }
            addView(line)
        }
    }

    private fun keyView(spec: KeySpec): View {
        val params = LayoutParams(0, LayoutParams.MATCH_PARENT, spec.weight).apply {
            setMargins(dp(2), dp(3), dp(2), dp(3))
        }
        val background = if (spec.alt) R.drawable.key_face_alt else R.drawable.key_face

        val view: View = if (spec.icon != 0) {
            ImageView(context).apply {
                setImageResource(spec.icon)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(10), dp(10), dp(10), dp(10))
                imageTintList = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.key_text)
                )
                contentDescription = when (spec.act) {
                    Act.BACKSPACE -> context.getString(R.string.cd_backspace)
                    Act.SHIFT -> context.getString(R.string.cd_shift)
                    Act.ENTER -> context.getString(R.string.cd_enter)
                    else -> null
                }
            }
        } else {
            TextView(context).apply {
                text = displayLabel(spec)
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.key_text))
                setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    if (spec.label != null && spec.act != Act.CHAR) 13f else 19f
                )
                includeFontPadding = false
            }
        }

        view.layoutParams = params
        view.setBackgroundResource(background)
        view.isClickable = true
        view.isFocusable = true
        view.tag = spec

        if (spec.act == Act.SHIFT && shift != ShiftState.OFF) {
            view.setBackgroundResource(R.drawable.key_face)
            (view as? ImageView)?.imageTintList =
                android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(
                        context,
                        if (shift == ShiftState.LOCKED) R.color.accent else R.color.key_text
                    )
                )
        }

        if (spec.act == Act.BACKSPACE) {
            view.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.isPressed = true
                        fire(spec, v)
                        startRepeat(v, spec)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.isPressed = false
                        stopRepeat()
                        true
                    }
                    else -> false
                }
            }
        } else {
            view.setOnClickListener { fire(spec, it) }
        }

        return view
    }

    private fun displayLabel(spec: KeySpec): String {
        spec.label?.let { return it }
        val t = spec.text ?: return ""
        return if (shift != ShiftState.OFF && layer != Layer.SYMBOLS) t.uppercase(Locale("pt", "BR")) else t
    }

    private fun startRepeat(view: View, spec: KeySpec) {
        stopRepeat()
        val r = object : Runnable {
            override fun run() {
                if (!view.isPressed) return
                fire(spec, view, haptic = false)
                handler.postDelayed(this, 55L)
            }
        }
        repeater = r
        handler.postDelayed(r, 420L)
    }

    private fun stopRepeat() {
        repeater?.let { handler.removeCallbacks(it) }
        repeater = null
    }

    private fun fire(spec: KeySpec, view: View, haptic: Boolean = true) {
        if (haptic) {
            view.performHapticFeedback(
                HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }
        when (spec.act) {
            Act.CHAR -> {
                val t = spec.text ?: return
                listener.onChar(displayLabel(spec).ifEmpty { t })
                if (shift == ShiftState.ON) setShift(ShiftState.OFF)
            }
            Act.SPACE -> listener.onChar(" ")
            Act.BACKSPACE -> listener.onBackspace()
            Act.ENTER -> listener.onEnter()
            Act.SHIFT -> {
                val now = System.currentTimeMillis()
                val doubleTap = now - lastShiftTap < 320L
                lastShiftTap = now
                setShift(
                    when {
                        doubleTap -> ShiftState.LOCKED
                        shift == ShiftState.OFF -> ShiftState.ON
                        else -> ShiftState.OFF
                    }
                )
            }
            Act.TO_SYMBOLS -> switchTo(Layer.SYMBOLS)
            Act.TO_LETTERS -> switchTo(Layer.LETTERS)
            Act.TO_ACCENTS -> switchTo(Layer.ACCENTS)
            Act.NEXT_IME -> listener.onNextIme()
        }
    }

    private fun switchTo(target: Layer) {
        layer = target
        build()
    }

    private fun setShift(state: ShiftState) {
        if (shift == state) return
        shift = state
        build()
    }

    /** Maiúscula automática no começo de uma frase, como qualquer teclado faz. */
    fun autoShift(on: Boolean) {
        if (shift == ShiftState.LOCKED) return
        setShift(if (on) ShiftState.ON else ShiftState.OFF)
    }

    fun reset() {
        layer = Layer.LETTERS
        shift = ShiftState.ON
        build()
    }

    override fun onDetachedFromWindow() {
        stopRepeat()
        super.onDetachedFromWindow()
    }
}
