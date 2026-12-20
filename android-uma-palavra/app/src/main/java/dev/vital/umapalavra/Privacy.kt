package dev.vital.umapalavra

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * Um teclado vê tudo: senha, cartão, conversa com médico, mensagem de banco.
 * Aqui fica a regra de quando ele simplesmente não olha para o que foi
 * digitado — nem para traduzir.
 *
 * Nada disso é opcional. Se um dia a tradução passar a usar servidor, esta
 * função é a diferença entre um produto e um vazamento.
 */
object Privacy {

    fun isSensitive(info: EditorInfo?): Boolean {
        if (info == null) return true

        // O app pediu explicitamente que o teclado não aprenda nada daqui.
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return true

        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION

        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_URI,
                InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS
            )

            // Número, telefone, data e hora: nada ali é frase para traduzir,
            // e senha numérica cai justamente aqui.
            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_PHONE,
            InputType.TYPE_CLASS_DATETIME -> true

            else -> false
        }
    }
}
