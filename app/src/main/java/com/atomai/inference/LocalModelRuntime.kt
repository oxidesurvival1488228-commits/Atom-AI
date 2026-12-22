package com.atomai.inference

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ModelRuntimeState(
    val ready: Boolean = false,
    val loading: Boolean = false,
    val generating: Boolean = false,
    val modelPath: String? = null,
    val response: String = "",
    val status: String? = null,
    val error: String? = null,
    val backend: String? = null,
    val supportsImages: Boolean = false
)

/**
 * Owns one LiteRT-LM engine and conversation on a dedicated single-thread executor.
 * Models are read from app-private storage; this class never downloads model files.
 */
class LocalModelRuntime(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AtomAI-LiteRT").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var loadedPath: String? = null
    private var loadedSupportsImages: Boolean = false
    private var loadedThreads: Int = 0
    private var loadedContextLength: Int = 0
    private var loadedSystemPrompt: String? = null
    private var loadedTemperature: Float? = null

    private val mutableState = MutableStateFlow(ModelRuntimeState())
    val state: StateFlow<ModelRuntimeState> = mutableState.asStateFlow()

    suspend fun loadModel(
        modelPath: String,
        systemPrompt: String,
        temperature: Float,
        supportsImages: Boolean,
        threads: Int,
        contextLength: Int
    ): Result<Unit> = withContext(dispatcher) {
        mutex.withLock {
            if (loadedPath == modelPath &&
                loadedSupportsImages == supportsImages &&
                loadedThreads == threads &&
                loadedContextLength == contextLength &&
                loadedSystemPrompt == systemPrompt &&
                loadedTemperature == temperature &&
                engine != null &&
                conversation != null
            ) {
                return@withLock Result.success(Unit)
            }
            releaseCurrent()
            mutableState.value = ModelRuntimeState(loading = true, modelPath = modelPath)
            val file = File(modelPath)
            if (!file.isFile || file.length() <= 0L) {
                val message = "Файл модели не найден: ${file.name}. Сначала загрузите модель."
                mutableState.value = ModelRuntimeState(error = message)
                return@withLock Result.failure(IllegalStateException(message))
            }

            val prompt = systemPrompt.ifBlank { "You are Atom AI, a helpful local assistant." }
            val sampler = SamplerConfig(
                topK = 40,
                topP = 0.95,
                temperature = temperature.toDouble()
            )

            fun initializeCandidate(backend: Backend, visionBackend: Backend?): Result<Engine> {
                var candidate: Engine? = null
                return try {
                    val created = Engine(
                        EngineConfig(
                            modelPath = file.absolutePath,
                            backend = backend,
                            visionBackend = visionBackend,
                            maxNumTokens = contextLength,
                            cacheDir = appContext.cacheDir.absolutePath
                        )
                    )
                    candidate = created
                    created.initialize()
                    Result.success(created)
                } catch (error: Exception) {
                    // LiteRT-LM may allocate native resources before initialize() fails.
                    // Close the partially-created engine before trying another backend.
                    candidate?.let { runCatching { it.close() } }
                    Result.failure(error)
                }
            }

            val gpuResult = initializeCandidate(
                backend = Backend.GPU(),
                visionBackend = if (supportsImages) Backend.GPU() else null
            )
            val initialized: Result<Pair<Engine, String>> = gpuResult
                .map { it to "GPU" }
                .recoverCatching { gpuError ->
                    initializeCandidate(
                        backend = Backend.CPU(threadCount = threads),
                        visionBackend = if (supportsImages) Backend.CPU(threadCount = threads) else null
                    ).getOrElse { cpuError ->
                        cpuError.addSuppressed(gpuError)
                        throw cpuError
                    } to "CPU"
                }

            val pair = initialized.getOrElse { error ->
                val message = error.message ?: "Не удалось инициализировать LiteRT-LM."
                mutableState.value = ModelRuntimeState(error = message)
                return@withLock Result.failure(error)
            }

            try {
                val newConversation = pair.first.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(prompt),
                        samplerConfig = sampler
                    )
                )
                engine = pair.first
                conversation = newConversation
                loadedPath = file.absolutePath
                loadedSupportsImages = supportsImages
                loadedThreads = threads
                loadedContextLength = contextLength
                loadedSystemPrompt = systemPrompt
                loadedTemperature = temperature
                mutableState.value = ModelRuntimeState(
                    ready = true,
                    modelPath = file.absolutePath,
                    backend = pair.second,
                    supportsImages = supportsImages
                )
                Result.success(Unit)
            } catch (error: Exception) {
                runCatching { pair.first.close() }
                mutableState.value = ModelRuntimeState(error = error.message ?: "Не удалось создать диалог.")
                Result.failure(error)
            }
        }
    }

    suspend fun generate(
        prompt: String,
        exposeStream: Boolean = true,
        statusLabel: String = "Думаю…",
        imagePaths: List<String> = emptyList()
    ): Result<String> = withContext(dispatcher) {
        mutex.withLock {
            val activeConversation = conversation
                ?: return@withLock Result.failure(IllegalStateException("Сначала загрузите модель."))
            if (imagePaths.isNotEmpty() && !mutableState.value.supportsImages) {
                return@withLock Result.failure(IllegalStateException("Выбранная модель не поддерживает анализ изображений. Используйте Atom Max 4.0."))
            }
            val missingImage = imagePaths.firstOrNull { !File(it).isFile }
            if (missingImage != null) {
                return@withLock Result.failure(IllegalArgumentException("Файл изображения не найден: $missingImage"))
            }
            mutableState.update { it.copy(generating = true, response = "", status = statusLabel, error = null) }
            val output = StringBuilder()
            try {
                val contents = buildList {
                    add(Content.Text(prompt))
                    imagePaths.forEach { add(Content.ImageFile(it)) }
                }
                activeConversation.sendMessageAsync(Contents.of(*contents.toTypedArray())).collect { chunk ->
                    val text = chunk.toString()
                    output.append(text)
                    if (exposeStream) mutableState.update { it.copy(response = output.toString()) }
                }
                val generatedText = output.toString()
                if (generatedText.isBlank() || isMalformedModelOutput(generatedText)) {
                    throw IllegalStateException(
                        "Модель вернула пустой или служебный ответ вместо текста. Попробуйте повторить запрос; если ошибка повторяется, проверьте файл модели и переключите backend в настройках диагностики."
                    )
                }
                Result.success(generatedText)
            } catch (error: CancellationException) {
                runCatching { activeConversation.cancelProcess() }
                throw error
            } catch (error: Exception) {
                mutableState.update { it.copy(error = error.message ?: "Ошибка генерации.") }
                Result.failure(error)
            } finally {
                mutableState.update { it.copy(generating = false, status = null) }
            }
        }
    }

    suspend fun startNewConversation(systemPrompt: String, temperature: Float): Result<Unit> =
        withContext(dispatcher) {
            mutex.withLock {
                val activeEngine = engine
                    ?: return@withLock Result.failure(IllegalStateException("Модель не загружена."))
                runCatching {
                    conversation?.close()
                    conversation = null
                    conversation = activeEngine.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(
                                systemPrompt.ifBlank { "You are Atom AI, a helpful local assistant." }
                            ),
                            samplerConfig = SamplerConfig(
                                topK = 40,
                                topP = 0.95,
                                temperature = temperature.toDouble()
                            )
                        )
                    )
                    mutableState.update { it.copy(response = "", error = null) }
                }.onFailure { error ->
                    mutableState.update { it.copy(error = error.message ?: "Не удалось создать новый диалог.") }
                }
            }
        }

    fun reportStatus(message: String?) {
        mutableState.update { it.copy(status = message) }
    }

    fun reportError(message: String) {
        mutableState.update { it.copy(status = null, error = message) }
    }

    suspend fun close() = withContext(dispatcher) {
        mutex.withLock { releaseCurrent() }
        dispatcher.close()
    }

    private fun releaseCurrent() {
        conversation?.let { runCatching { it.close() } }
        conversation = null
        engine?.let { runCatching { it.close() } }
        engine = null
        loadedPath = null
        loadedSupportsImages = false
        loadedThreads = 0
        loadedContextLength = 0
        loadedSystemPrompt = null
        loadedTemperature = null
        mutableState.value = ModelRuntimeState()
    }
}

object LocalModelRuntimeProvider {
    @Volatile
    private var instance: LocalModelRuntime? = null

    fun get(context: Context): LocalModelRuntime =
        instance ?: synchronized(this) {
            instance ?: LocalModelRuntime(context.applicationContext).also { instance = it }
        }
}


/** Detects a tiny known class of tokenizer/control-token leaks without rejecting normal multilingual replies. */
internal fun isMalformedModelOutput(text: String): Boolean {
    val normalized = text.trim()
    if (normalized.equals("end", ignoreCase = true)) return true
    return Regex("(?is)^end\\s*[\\u4E00-\\u9FFF\\u3400-\\u4DBF]$").matches(normalized)
}
