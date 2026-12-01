package com.arturojorge.jarvis.mail

import com.anthropic.client.AnthropicClient
import com.anthropic.core.JsonValue
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.arturojorge.jarvis.claude.ClaudeRefusalException
import com.arturojorge.jarvis.claude.MailSummaryIncompleteException
import com.arturojorge.jarvis.claude.MissingApiKeyException
import com.arturojorge.jarvis.claude.UsageKind
import com.arturojorge.jarvis.claude.UsageRecorder
import com.arturojorge.jarvis.claude.rethrowFatal
import com.arturojorge.jarvis.claude.tokensOf
import com.arturojorge.jarvis.settings.SettingsStore
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class MailVerdict(val id: String, val resumen: String, val urgente: Boolean, val motivo: String)
@Serializable
data class MailSummary(val resumenGeneral: String, val mails: List<MailVerdict>)

fun buildMailPrompt(mails: List<MailItem>, rules: List<String>): String = buildString {
    appendLine("Resume en español los mails de mi bandeja de entrada de las últimas 24 h.")
    appendLine("Da un resumen general breve y, para cada mail (usando su id), un resumen de una línea, si es urgente y el motivo en una línea (vacío si no es urgente).")
    if (rules.isNotEmpty()) {
        appendLine()
        appendLine("Preferencias del usuario sobre urgencia:")
        rules.forEach { appendLine("- $it") }
    }
    mails.forEach {
        appendLine()
        appendLine("id: ${it.id}")
        appendLine("De: ${it.from}")
        appendLine("Asunto: ${it.subject}")
        appendLine("Fecha: ${it.date.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)}")
        appendLine("Fragmento: ${it.snippet}")
    }
}

private val lenientJson = Json { ignoreUnknownKeys = true }

fun parseMailSummary(text: String): MailSummary = lenientJson.decodeFromString(text)

private fun objectSchema(vararg props: Pair<String, Any>) = mapOf(
    "type" to "object",
    "properties" to mapOf(*props),
    "required" to props.map { it.first },
    "additionalProperties" to false,
)

// Esquema a mano: el outputConfig(Class) del SDK genera el esquema con victools, que usa APIs de reflexión que ART no tiene.
private val mailSummarySchema = objectSchema(
    "resumenGeneral" to mapOf("type" to "string"),
    "mails" to mapOf(
        "type" to "array",
        "items" to objectSchema(
            "id" to mapOf("type" to "string"),
            "resumen" to mapOf("type" to "string"),
            "urgente" to mapOf("type" to "boolean"),
            "motivo" to mapOf("type" to "string"),
        ),
    ),
)

fun buildMailParams(model: String, mails: List<MailItem>, rules: List<String>): MessageCreateParams =
    MessageCreateParams.builder()
        .model(model)
        .maxTokens(16000L)
        .outputConfig(
            OutputConfig.builder()
                .effort(OutputConfig.Effort.MEDIUM)
                .format(
                    JsonOutputFormat.builder()
                        .schema(JsonOutputFormat.Schema.builder().putAllAdditionalProperties(mailSummarySchema.mapValues { JsonValue.from(it.value) }).build())
                        .build(),
                )
                .build(),
        )
        .addUserMessage(buildMailPrompt(mails, rules))
        .build()

class MailSummarizer(
    private val clientFactory: suspend () -> AnthropicClient?,
    private val settings: SettingsStore,
    private val recorder: UsageRecorder = UsageRecorder { _, _, _ -> },
) {
    suspend fun summarize(mails: List<MailItem>, rules: List<String>): MailSummary = withContext(Dispatchers.IO) {
        val client = clientFactory() ?: throw MissingApiKeyException()
        try {
            val model = settings.settings.first().model
            val response = client.messages().create(buildMailParams(model, mails, rules))
            // Se registra antes de revisar stopReason: esa respuesta también se pagó.
            try { recorder.record(UsageKind.MAILS, model, tokensOf(response.usage())) } catch (e: Throwable) { e.rethrowFatal() }
            when (response.stopReason().orElse(null)) {
                StopReason.REFUSAL -> throw ClaudeRefusalException()
                StopReason.MAX_TOKENS -> throw MailSummaryIncompleteException()
                else -> {}
            }
            // JSON inválido lanza SerializationException → mensaje genérico vía userMessageFor.
            parseMailSummary(response.content().firstNotNullOf { it.text().orElse(null) }.text())
        } finally {
            // close() libera sockets: en el hilo principal Android lanza NetworkOnMainThreadException.
            withContext(NonCancellable) { client.close() }
        }
    }
}
