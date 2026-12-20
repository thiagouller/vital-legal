package dev.vital.umapalavra

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

/**
 * A tela do app. Serve para três coisas e nada mais: ativar o teclado,
 * baixar o modelo de tradução e olhar as palavras guardadas.
 */
class MainActivity : AppCompatActivity() {

    private val translator = PtEnTranslator()

    private lateinit var modelStatus: TextView
    private lateinit var btnModel: Button
    private lateinit var wordList: LinearLayout
    private lateinit var vocabEmpty: TextView
    private lateinit var vocabCount: TextView
    private lateinit var btnClear: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        modelStatus = findViewById(R.id.modelStatus)
        btnModel = findViewById(R.id.btnModel)
        wordList = findViewById(R.id.wordList)
        vocabEmpty = findViewById(R.id.vocabEmpty)
        vocabCount = findViewById(R.id.vocabCount)
        btnClear = findViewById(R.id.btnClear)

        findViewById<Button>(R.id.btnEnable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        findViewById<Button>(R.id.btnPick).setOnClickListener {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }

        btnModel.setOnClickListener { downloadModel() }

        btnClear.setOnClickListener {
            Vocabulary.clear(this)
            renderWords()
        }
    }

    override fun onResume() {
        super.onResume()
        renderWords()
        checkModel()
    }

    override fun onDestroy() {
        translator.close()
        super.onDestroy()
    }

    private fun checkModel() {
        lifecycleScope.launch {
            val ready = translator.isModelReady()
            modelStatus.setText(if (ready) R.string.model_ready else R.string.model_absent)
            btnModel.visibility = if (ready) View.GONE else View.VISIBLE
        }
    }

    private fun downloadModel() {
        btnModel.isEnabled = false
        modelStatus.setText(R.string.model_downloading)
        lifecycleScope.launch {
            try {
                translator.downloadModel(requireWifi = false)
                modelStatus.setText(R.string.model_ready)
                btnModel.visibility = View.GONE
            } catch (e: Exception) {
                modelStatus.setText(R.string.model_failed)
            } finally {
                btnModel.isEnabled = true
            }
        }
    }

    private fun renderWords() {
        val words = Vocabulary.all(this)
        wordList.removeAllViews()
        vocabCount.text = words.size.toString()
        vocabEmpty.visibility = if (words.isEmpty()) View.VISIBLE else View.GONE
        btnClear.visibility = if (words.isEmpty()) View.GONE else View.VISIBLE

        words.forEach { word ->
            wordList.addView(row(word))
        }
    }

    private fun row(word: SavedWord): View {
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }

        val english = TextView(this).apply {
            text = word.en
            setTextColor(ContextCompat.getColor(context, R.color.accent))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val portuguese = TextView(this).apply {
            text = word.pt
            setTextColor(ContextCompat.getColor(context, R.color.page_muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        line.addView(english)
        line.addView(portuguese)

        val divider = View(this).apply {
            setBackgroundColor(ContextCompat.getColor(context, R.color.page_line))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(line)
            addView(divider)
        }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
