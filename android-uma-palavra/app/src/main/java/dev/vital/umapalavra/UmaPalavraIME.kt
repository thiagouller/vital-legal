package dev.vital.umapalavra

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * O teclado.
 *
 * O fluxo é curto de propósito: a pessoa digita, a gente lê a frase que está
 * sendo escrita, traduz no próprio aparelho, escolhe uma palavra e mostra.
 * Tudo que não for isso fica fora daqui.
 */
class UmaPalavraIME : InputMethodService(), KeyboardView.Listener, SuggestionStrip.Listener {

    private lateinit var strip: SuggestionStrip
    private lateinit var keyboard: KeyboardView

    private val translator = PtEnTranslator()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    private var translateJob: Job? = null
    private var pendingRun: Runnable? = null

    private var sensitiveField = false
    private var modelReady = false
    private var translationOn = true

    /** A palavra que está acesa agora, para o coração saber o que guardar. */
    private var focusPt: String? = null
    private var focusEn: String? = null
    /** Pares já pontuados da frase atual, do mais útil para o menos. */
    private var ranked: List<Triple<Double, String, String>> = emptyList()
    private var rankedIndex = 0
    private var lastSentence: String = ""
    private var lastEnglish: String = ""

    companion object {
        private const val DEBOUNCE_MS = 420L
        private const val CONTEXT_CHARS = 220
        private const val MIN_CHARS = 3

        /** Quantas palavras da frase chegam a ser traduzidas para comparação. */
        private const val MAX_CANDIDATES = 4
    }

    override fun onCreate() {
        super.onCreate()
        translationOn = Vocabulary.isTranslationOn(this)
        scope.launch { modelReady = translator.isModelReady() }
    }

    override fun onCreateInputView(): View {
        strip = SuggestionStrip(this, this)
        keyboard = KeyboardView(this, this)

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(
                strip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                keyboard,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    resources.displayMetrics.heightPixels * 35 / 100
                )
            )
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)

        sensitiveField = Privacy.isSensitive(info)
        translationOn = Vocabulary.isTranslationOn(this)

        keyboard.reset()
        strip.setCount(Vocabulary.all(this).size)
        strip.setTranslationOn(translationOn)
        clearFocus()

        scope.launch {
            modelReady = translator.isModelReady()
            refreshHint()
        }
        refreshHint()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        cancelPending()
        clearFocus()
    }

    override fun onDestroy() {
        cancelPending()
        scope.cancel()
        translator.close()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- teclas

    override fun onChar(text: String) {
        currentInputConnection?.commitText(text, 1)
        onTextChanged()
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (selected.isNullOrEmpty()) ic.deleteSurroundingText(1, 0) else ic.commitText("", 1)
        onTextChanged()
    }

    override fun onEnter() {
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        if (action != null && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            currentInputConnection?.performEditorAction(action)
        } else {
            currentInputConnection?.commitText("\n", 1)
        }
        onTextChanged()
    }

    override fun onNextIme() {
        val manager = getSystemService(InputMethodManager::class.java)
        manager?.showInputMethodPicker()
    }

    // ------------------------------------------------------------- tradução

    private fun onTextChanged() {
        val sentence = currentSentence()
        keyboard.autoShift(sentence.isEmpty())

        if (!translationOn || sensitiveField || !modelReady) {
            refreshHint()
            return
        }
        if (sentence.length < MIN_CHARS) {
            cancelPending()
            clearFocus()
            refreshHint()
            return
        }
        if (sentence == lastSentence) return

        cancelPending()
        val run = Runnable { translate(sentence) }
        pendingRun = run
        handler.postDelayed(run, DEBOUNCE_MS)
    }

    /** A frase que está sendo escrita agora, do último ponto final até o cursor. */
    private fun currentSentence(): String {
        val before = currentInputConnection
            ?.getTextBeforeCursor(CONTEXT_CHARS, 0)
            ?.toString()
            ?: return ""

        val cut = before.indexOfLast { it == '.' || it == '!' || it == '?' || it == '\n' }
        return (if (cut >= 0) before.substring(cut + 1) else before).trim()
    }

    private fun translate(sentence: String) {
        translateJob?.cancel()
        translateJob = scope.launch {
            val english = translator.translate(sentence) ?: return@launch

            lastSentence = sentence
            lastEnglish = english
            ranked = rank(sentence)
            rankedIndex = 0

            show(english, 0)
        }
    }

    /**
     * Traduz as primeiras candidatas e ordena pelo que realmente ensina.
     *
     * Só a tradução revela que "contrato" virou "contract" e portanto não
     * vale a ficha. Por isso a escolha acontece aqui, depois de traduzir, e
     * não antes.
     */
    private suspend fun rank(sentence: String): List<Triple<Double, String, String>> {
        val pool = WordPicker.candidates(sentence, Vocabulary.knownPt(this))
            .take(MAX_CANDIDATES)

        return pool.mapNotNull { pt ->
            val en = translator.translate(pt) ?: return@mapNotNull null
            val score = WordPicker.learningScore(pt, en)
            if (score < 0) null else Triple(score, pt, en)
        }.sortedByDescending { it.first }
    }

    private fun show(english: String, index: Int) {
        val entry = ranked.getOrNull(index)
        focusPt = entry?.second
        focusEn = entry?.third

        val range = entry?.let { WordPicker.locate(english, it.third) }
        strip.showTranslation(english, range, entry?.second)
        strip.setSaved(entry != null && Vocabulary.contains(this, entry.third))
    }

    private fun refreshHint() {
        if (!::strip.isInitialized) return
        when {
            sensitiveField -> strip.showHint("Campo protegido — nada daqui é traduzido.")
            !translationOn -> strip.showHint("Tradução desligada.")
            !modelReady -> strip.showHint("Abra o app Uma Palavra para baixar o modelo.")
            focusPt == null -> strip.showHint("Escreva em português.")
        }
    }

    private fun clearFocus() {
        focusPt = null
        focusEn = null
        ranked = emptyList()
        rankedIndex = 0
        lastSentence = ""
        lastEnglish = ""
    }

    private fun cancelPending() {
        pendingRun?.let { handler.removeCallbacks(it) }
        pendingRun = null
        translateJob?.cancel()
        translateJob = null
    }

    // ---------------------------------------------------------------- barra

    override fun onHeart() {
        val en = focusEn ?: return
        val pt = focusPt ?: return
        val nowSaved = Vocabulary.toggle(this, en, pt)
        strip.setSaved(nowSaved)
        strip.setCount(Vocabulary.all(this).size)
    }

    /** Trocar de palavra sem pagar outra tradução: a frase já está pronta. */
    override fun onPillTapped() {
        if (ranked.size <= 1 || lastEnglish.isEmpty()) return
        rankedIndex = (rankedIndex + 1) % ranked.size
        show(lastEnglish, rankedIndex)
    }

    override fun onToggleTranslation() {
        translationOn = !translationOn
        Vocabulary.setTranslationOn(this, translationOn)
        strip.setTranslationOn(translationOn)
        if (translationOn) {
            lastSentence = ""
            onTextChanged()
        } else {
            cancelPending()
            clearFocus()
            refreshHint()
        }
    }
}
