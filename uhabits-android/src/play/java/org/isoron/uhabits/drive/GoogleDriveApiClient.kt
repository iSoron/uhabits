/*
 * Copyright (C) 2016-2026 Álinson Santos Xavier <git@axavier.org>
 *
 * This file is part of Loop Habit Tracker.
 *
 * Loop Habit Tracker is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * Loop Habit Tracker is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.isoron.uhabits.drive

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

class DriveUploadException(
    message: String,
    val isRetryable: Boolean,
    val authRequired: Boolean = false,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * Minimal Google Drive REST v3 client using [HttpURLConnection] and the user's
 * OAuth2 token (scoped strictly to `drive.file`). Sends data exclusively to
 * the user's own Google Drive.
 */
class GoogleDriveApiClient(private val accessToken: String) {

    fun ensureExportFolderPath(): String {
        val rootFolderId = findOrCreateFolder(
            name = DriveExportConstants.ROOT_FOLDER_NAME,
            parentId = "root"
        )
        return findOrCreateFolder(
            name = DriveExportConstants.EXPORTS_FOLDER_NAME,
            parentId = rootFolderId
        )
    }

    fun upsertCsvFile(folderId: String, fileName: String, content: ByteArray) {
        upsertFile(folderId, fileName, DriveExportConstants.CSV_MIME_TYPE, content)
    }

    fun upsertZipFile(folderId: String, fileName: String, content: ByteArray) {
        upsertFile(folderId, fileName, DriveExportConstants.ZIP_MIME_TYPE, content)
    }

    fun upsertFile(folderId: String, fileName: String, mimeType: String, content: ByteArray) {
        val existingId = findItemId(
            name = fileName,
            parentId = folderId,
            mimeType = null
        )
        if (existingId != null) {
            updateFileMedia(existingId, mimeType, content)
        } else {
            createMultipartFile(folderId, fileName, mimeType, content)
        }
    }

    fun deleteOtherFilesInFolder(folderId: String, keepFileNames: Set<String>) {
        val query = listOf(
            "'${escapeQueryValue(folderId)}' in parents",
            "trashed = false",
            "mimeType != '${escapeQueryValue(DriveExportConstants.FOLDER_MIME_TYPE)}'"
        ).joinToString(" and ")
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val url = "$DRIVE_API_BASE/files?q=$encodedQuery&fields=files(id,name)&pageSize=100&spaces=drive"
        val responseBody = executeRequest(url = url, method = "GET")
        val files = JSONObject(responseBody).optJSONArray("files") ?: return
        for (i in 0 until files.length()) {
            val file = files.getJSONObject(i)
            val name = file.optString("name")
            if (name !in keepFileNames) {
                val fileId = file.getString("id")
                val encodedId = URLEncoder.encode(fileId, "UTF-8")
                executeRequest(url = "$DRIVE_API_BASE/files/$encodedId", method = "DELETE")
            }
        }
    }

    private fun findOrCreateFolder(name: String, parentId: String): String {
        val existing = findItemId(
            name = name,
            parentId = parentId,
            mimeType = DriveExportConstants.FOLDER_MIME_TYPE
        )
        if (existing != null) return existing

        val metadata = JSONObject()
            .put("name", name)
            .put("mimeType", DriveExportConstants.FOLDER_MIME_TYPE)
            .put("parents", JSONArray().put(parentId))

        val url = "$DRIVE_API_BASE/files?fields=id"
        val responseBody = executeRequest(
            url = url,
            method = "POST",
            contentType = "application/json; charset=UTF-8",
            body = metadata.toString().toByteArray(StandardCharsets.UTF_8)
        )
        return JSONObject(responseBody).getString("id")
    }

    private fun findItemId(name: String, parentId: String, mimeType: String?): String? {
        val queryParts = mutableListOf(
            "name = '${escapeQueryValue(name)}'",
            "'${escapeQueryValue(parentId)}' in parents",
            "trashed = false"
        )
        if (mimeType != null) {
            queryParts.add("mimeType = '${escapeQueryValue(mimeType)}'")
        }
        val query = queryParts.joinToString(" and ")
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val url = "$DRIVE_API_BASE/files?q=$encodedQuery&fields=files(id,name)&pageSize=1&spaces=drive"
        val responseBody = executeRequest(url = url, method = "GET")
        val files = JSONObject(responseBody).optJSONArray("files") ?: return null
        if (files.length() == 0) return null
        return files.getJSONObject(0).getString("id")
    }

    private fun createMultipartFile(
        folderId: String,
        fileName: String,
        mimeType: String,
        content: ByteArray
    ) {
        val boundary = "uhabits_${UUID.randomUUID().toString().replace("-", "")}"
        val metadata = JSONObject()
            .put("name", fileName)
            .put("mimeType", mimeType)
            .put("parents", JSONArray().put(folderId))

        val header = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString())
            append("\r\n--$boundary\r\n")
            append("Content-Type: $mimeType\r\n\r\n")
        }.toByteArray(StandardCharsets.UTF_8)
        val footer = "\r\n--$boundary--\r\n".toByteArray(StandardCharsets.UTF_8)
        val payload = header + content + footer

        val url = "$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id"
        executeRequest(
            url = url,
            method = "POST",
            contentType = "multipart/related; boundary=$boundary",
            body = payload
        )
    }

    private fun updateFileMedia(fileId: String, mimeType: String, content: ByteArray) {
        // Use POST + X-HTTP-Method-Override for reliable PATCH semantics on HttpURLConnection.
        val encodedId = URLEncoder.encode(fileId, "UTF-8")
        val url = "$DRIVE_UPLOAD_BASE/files/$encodedId?uploadType=media&fields=id"
        executeRequest(
            url = url,
            method = "POST",
            methodOverride = "PATCH",
            contentType = mimeType,
            body = content
        )
    }

    private fun executeRequest(
        url: String,
        method: String,
        methodOverride: String? = null,
        contentType: String? = null,
        body: ByteArray? = null
    ): String {
        val connection = (URL(url).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.useCaches = false
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            if (methodOverride != null) {
                connection.setRequestProperty("X-HTTP-Method-Override", methodOverride)
            }
            if (contentType != null) {
                connection.setRequestProperty("Content-Type", contentType)
            }
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) return text

            val detail = extractErrorMessage(text, code)
            when (code) {
                HttpURLConnection.HTTP_UNAUTHORIZED,
                HttpURLConnection.HTTP_FORBIDDEN -> throw DriveUploadException(
                    message = "Authorization failed (HTTP $code): $detail",
                    isRetryable = false,
                    authRequired = true
                )
                HttpURLConnection.HTTP_CLIENT_TIMEOUT,
                429 -> throw DriveUploadException(
                    message = "Temporary Drive error (HTTP $code): $detail",
                    isRetryable = true
                )
                in 500..599 -> throw DriveUploadException(
                    message = "Google Drive server error (HTTP $code): $detail",
                    isRetryable = true
                )
                else -> throw DriveUploadException(
                    message = "Google Drive request failed (HTTP $code): $detail",
                    isRetryable = false
                )
            }
        } catch (e: DriveUploadException) {
            throw e
        } catch (e: IOException) {
            throw DriveUploadException(
                message = e.message ?: "Network error while uploading to Google Drive",
                isRetryable = true,
                cause = e
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun extractErrorMessage(responseBody: String, statusCode: Int): String {
        return try {
            val errorObj = JSONObject(responseBody).optJSONObject("error")
            errorObj?.optString("message")?.takeIf { it.isNotBlank() } ?: "HTTP $statusCode"
        } catch (_: Exception) {
            responseBody.take(120).ifBlank { "HTTP $statusCode" }
        }
    }

    private fun escapeQueryValue(value: String): String {
        return value.replace("\\", "\\\\").replace("'", "\\'")
    }

    companion object {
        private const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
        private const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
    }
}
