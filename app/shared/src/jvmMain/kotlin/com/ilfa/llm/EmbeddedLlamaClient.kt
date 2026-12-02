package com.ilfa.llm

import com.ilfa.platform.AppDataPaths
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelProgress
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelSetup
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelStatus
import com.sonchasapps.ilfa_analitics.llm.api.LocalTextGenerationClient
import com.sonchasapps.ilfa_analitics.llm.api.TextGenerationRequest
import com.sonchasapps.ilfa_analitics.llm.api.TextGenerationResult
import com.sonchasapps.ilfa_analitics.llm.prompt.MarketingPrompts
import de.kherud.llama.InferenceParameters
import de.kherud.llama.LlamaModel
import de.kherud.llama.ModelParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.Duration

object EmbeddedModelLocator {
    const val MODEL_FILENAME = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
    const val MODEL_DOWNLOAD_URL =
        "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/$MODEL_FILENAME"

    fun findExistingModel(): Path? {
        val candidates = listOf(
            Paths.get("models", MODEL_FILENAME),
            Paths.get("..", "models", MODEL_FILENAME),
            Paths.get("..", "..", "models", MODEL_FILENAME),
            AppDataPaths.resolveAppDataDirectory().resolve("models").resolve(MODEL_FILENAME),
        )
        return candidates
            .map { it.toAbsolutePath().normalize() }
            .firstOrNull { Files.isRegularFile(it) && Files.size(it) > 10_000_000L }
    }

    fun targetDownloadPath(): Path {
        val projectModels = Paths.get("models").toAbsolutePath().normalize()
        val dir = if (Files.isDirectory(projectModels) || Files.isDirectory(Paths.get("app"))) {
            projectModels
        } else {
            AppDataPaths.resolveAppDataDirectory().resolve("models")
        }
        Files.createDirectories(dir)
        return dir.resolve(MODEL_FILENAME)
    }
}

class EmbeddedModelSetup(
    private val modelLocator: () -> Path? = EmbeddedModelLocator::findExistingModel,
) : LocalModelSetup {

    override suspend fun status(): LocalModelStatus = withContext(Dispatchers.IO) {
        LocalModelStatus(
            ollamaAvailable = true, // Embedded llama.cpp runtime is bundled in the app.
            modelInstalled = modelLocator() != null,
        )
    }

    override fun download(): Flow<LocalModelProgress> = channelFlow {
        withContext(Dispatchers.IO) {
            val existing = modelLocator()
            if (existing != null) {
                trySend(LocalModelProgress("Модель уже установлена в проекте", 1L, 1L))
                return@withContext
            }
            val target = EmbeddedModelLocator.targetDownloadPath()
            val tempFile = File(target.toFile().parentFile, "${EmbeddedModelLocator.MODEL_FILENAME}.part")
            val client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(15))
                .build()
            val request = HttpRequest.newBuilder(URI(EmbeddedModelLocator.MODEL_DOWNLOAD_URL))
                .timeout(Duration.ofMinutes(30))
                .GET()
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofInputStream())
            if (response.statusCode() !in 200..299) {
                throw IllegalStateException("Download failed with HTTP ${response.statusCode()}")
            }
            val total = response.headers().firstValueAsLong("Content-Length").let {
                if (it.isPresent) it.asLong else null
            }
            var downloaded = 0L
            response.body().use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        trySend(LocalModelProgress("Загрузка модели Qwen2.5 0.5B", downloaded, total))
                    }
                }
            }
            Files.move(tempFile.toPath(), target, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            trySend(LocalModelProgress("Модель загружена", downloaded, downloaded))
        }
    }
}

class EmbeddedLlamaTextGenerationClient(
    private val modelLocator: () -> Path? = EmbeddedModelLocator::findExistingModel,
) : LocalTextGenerationClient, AutoCloseable {

    private val mutex = Mutex()
    private var loadedModel: LlamaModel? = null
    private var loadedPath: Path? = null

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        modelLocator() != null
    }

    override suspend fun generate(request: TextGenerationRequest): TextGenerationResult =
        withContext(Dispatchers.IO) {
            val modelPath = modelLocator()
                ?: return@withContext fallback("Файл встроенной модели Qwen2.5 0.5B не найден в папке models/.")
            try {
                val system = PiiRedactor.redact(request.systemPrompt ?: MarketingPrompts.systemPrompt)
                val prompt = PiiRedactor.redact(request.prompt)
                val formatted = buildString {
                    append("<|im_start|>system\n")
                    append(system)
                    append("<|im_end|>\n<|im_start|>user\n")
                    append(prompt)
                    append("<|im_end|>\n<|im_start|>assistant\n")
                }

                val rawOutput = mutex.withLock {
                    val model = ensureLoaded(modelPath)
                    val params = InferenceParameters(formatted)
                        .setTemperature(0.35f)
                        .setNPredict(request.maxTokens)
                        .setStopStrings("<|im_end|>", "<|endoftext|>")
                    model.complete(params)
                }

                val cleaned = rawOutput
                    .replace("<|im_end|>", "")
                    .replace("<|endoftext|>", "")
                    .trim()
                if (cleaned.isBlank()) {
                    fallback("Встроенная модель вернула пустой ответ.")
                } else {
                    TextGenerationResult(text = cleaned, isFallback = false)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                fallback("Не удалось запустить встроенную локальную модель.")
            }
        }

    private fun ensureLoaded(path: Path): LlamaModel {
        val current = loadedModel
        if (current != null && loadedPath == path) return current
        current?.close()
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val params = ModelParameters()
            .setModel(path.toString())
            .setCtxSize(2048)
            .setThreads(threads)
        val created = LlamaModel(params)
        loadedModel = created
        loadedPath = path
        return created
    }

    override fun close() {
        loadedModel?.close()
        loadedModel = null
        loadedPath = null
    }

    private fun fallback(reason: String) = TextGenerationResult(
        text = reason,
        isFallback = true,
    )
}
