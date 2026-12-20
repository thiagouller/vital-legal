package dev.vital.umapalavra

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Espera uma Task do Google Play Services dentro de uma corrotina. */
suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        when {
            task.isCanceled -> cont.cancel()
            task.isSuccessful -> {
                @Suppress("UNCHECKED_CAST")
                cont.resume(task.result as T)
            }
            else -> cont.resumeWithException(
                task.exception ?: RuntimeException("A tradução falhou sem dizer por quê.")
            )
        }
    }
}

/**
 * Tradução português → inglês rodando no próprio aparelho.
 *
 * O ML Kit baixa um modelo de uns 30 MB na primeira vez e depois disso nada
 * mais sai do telefone. Num teclado isso não é só economia: é o que
 * torna o produto aceitável, porque um teclado enxerga tudo que a pessoa
 * escreve.
 */
class PtEnTranslator {

    private val options = TranslatorOptions.Builder()
        .setSourceLanguage(TranslateLanguage.PORTUGUESE)
        .setTargetLanguage(TranslateLanguage.ENGLISH)
        .build()

    private val client: Translator by lazy { Translation.getClient(options) }

    /** O inglês já vem embutido no ML Kit; só o português precisa ser baixado. */
    private val ptModel = TranslateRemoteModel.Builder(TranslateLanguage.PORTUGUESE).build()

    private val cache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 150
    }

    suspend fun isModelReady(): Boolean = try {
        RemoteModelManager.getInstance().isModelDownloaded(ptModel).await()
    } catch (e: Exception) {
        false
    }

    /** Baixa o modelo. Só precisa de rede aqui, uma vez na vida do aparelho. */
    suspend fun downloadModel(requireWifi: Boolean = false) {
        val conditions = DownloadConditions.Builder().apply {
            if (requireWifi) requireWifi()
        }.build()
        client.downloadModelIfNeeded(conditions).await()
    }

    suspend fun deleteModel() {
        RemoteModelManager.getInstance().deleteDownloadedModel(ptModel).await()
    }

    /** Devolve null quando a tradução falha, para quem chama simplesmente não mostrar nada. */
    suspend fun translate(text: String): String? {
        val key = text.trim()
        if (key.isEmpty()) return null
        cache[key]?.let { return it }
        return try {
            val out = client.translate(key).await().trim()
            if (out.isEmpty()) null else {
                cache[key] = out
                out
            }
        } catch (e: Exception) {
            null
        }
    }

    fun close() {
        try {
            client.close()
        } catch (e: Exception) {
            // Fechar duas vezes não é um problema que valha propagar.
        }
    }
}
