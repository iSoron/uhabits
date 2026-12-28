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

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit

/**
 * Handles Google Drive OAuth authorization using only the least-privilege
 * [DriveExportConstants.DRIVE_FILE_SCOPE] scope via [AuthorizationClient].
 */
class GoogleDriveAuthProvider(context: Context) {

    private val authorizationClient: AuthorizationClient =
        Identity.getAuthorizationClient(context.applicationContext)

    private fun buildRequest(accountEmail: String?): AuthorizationRequest {
        val builder = AuthorizationRequest.Builder()
            .setRequestedScopes(listOf(Scope(DriveExportConstants.DRIVE_FILE_SCOPE)))
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail, GOOGLE_ACCOUNT_TYPE))
        }
        return builder.build()
    }

    fun requestInteractiveAuthorization(
        accountEmail: String?,
        onAuthorized: (AuthorizationResult) -> Unit,
        onResolutionRequired: (IntentSender) -> Unit,
        onError: (Exception) -> Unit
    ) {
        authorizationClient.authorize(buildRequest(accountEmail))
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pendingIntent = result.pendingIntent
                    if (pendingIntent != null) {
                        onResolutionRequired(pendingIntent.intentSender)
                    } else {
                        onError(IllegalStateException("Missing consent IntentSender"))
                    }
                } else {
                    onAuthorized(result)
                }
            }
            .addOnFailureListener { e -> onError(e) }
    }

    fun getResultFromIntent(data: Intent): AuthorizationResult {
        return authorizationClient.getAuthorizationResultFromIntent(data)
    }

    /**
     * Fetches an OAuth2 access token non-interactively for background workers.
     * Throws [DriveUploadException] with `authRequired = true` if user consent
     * or sign-in is required again.
     */
    fun getAccessTokenBlocking(accountEmail: String?): String {
        val result = try {
            Tasks.await(
                authorizationClient.authorize(buildRequest(accountEmail)),
                AUTH_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )
        } catch (e: Exception) {
            throw DriveUploadException(
                message = e.message ?: "Failed to obtain Google Drive token",
                isRetryable = true,
                authRequired = false,
                cause = e
            )
        }

        if (result.hasResolution()) {
            throw DriveUploadException(
                message = "Google Drive authorization expired. Reconnect in Settings.",
                isRetryable = false,
                authRequired = true
            )
        }

        return result.accessToken ?: throw DriveUploadException(
            message = "Google Drive did not return an access token.",
            isRetryable = false,
            authRequired = true
        )
    }

    companion object {
        private const val GOOGLE_ACCOUNT_TYPE = "com.google"
        private const val AUTH_TIMEOUT_SECONDS = 30L
    }
}
