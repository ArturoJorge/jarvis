package com.arturojorge.jarvis.tasks

import com.arturojorge.jarvis.google.GoogleAuth
import com.arturojorge.jarvis.google.call
import java.time.LocalDate
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

interface TasksRepository {
    /** Pendientes con fecha de entrega hasta [dueBefore] (quien llama filtra el rango exacto). */
    suspend fun pending(dueBefore: LocalDate): List<TaskItem>
    suspend fun create(title: String, due: LocalDate, notes: String?)
    suspend fun complete(id: String)
}

private const val TASKS_URL = "https://tasks.googleapis.com/tasks/v1/lists/@default/tasks"
private val JSON = "application/json".toMediaType()

class GoogleTasksRepository(private val auth: GoogleAuth, private val http: OkHttpClient) : TasksRepository {
    override suspend fun pending(dueBefore: LocalDate): List<TaskItem> {
        val url = TASKS_URL.toHttpUrl().newBuilder()
            .addQueryParameter("showCompleted", "false")
            .addQueryParameter("dueMax", "${dueBefore}T00:00:00.000Z")
            .addQueryParameter("maxResults", "100")
            .build()
        // shortcut: ignora nextPageToken (100 por página); paginar si alguien acumula más entregas pendientes
        return parseTasks(auth.call(http, Request.Builder().url(url)))
    }

    override suspend fun create(title: String, due: LocalDate, notes: String?) {
        val req = Request.Builder().url(TASKS_URL).post(taskRequestBody(title, due, notes).toRequestBody(JSON))
        // Sin leer el cuerpo: tras un 2xx la tarea existe (igual que createEvent).
        auth.call(http, req, readBody = false)
    }

    override suspend fun complete(id: String) {
        val req = Request.Builder().url(TASKS_URL.toHttpUrl().newBuilder().addPathSegment(id).build()).patch("""{"status":"completed"}""".toRequestBody(JSON))
        auth.call(http, req, readBody = false)
    }
}
