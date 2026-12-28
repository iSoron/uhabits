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

import android.app.Activity
import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.google.android.gms.auth.api.identity.AuthorizationResult
import org.isoron.uhabits.R
import java.text.DateFormat
import java.util.Date

/**
 * Binds the opt-in Google Drive CSV export preferences for the `play` flavor.
 */
class DriveExportSettings {

    private var fragment: PreferenceFragmentCompat? = null
    private var authProvider: GoogleDriveAuthProvider? = null
    private var drivePrefs: DriveExportPreferences? = null
    private var authLauncher: ActivityResultLauncher<IntentSenderRequest>? = null
    private var enableAfterAuth: Boolean = false
    private var isUpdatingToggle: Boolean = false

    fun attach(fragment: PreferenceFragmentCompat) {
        this.fragment = fragment
        fragment.addPreferencesFromResource(R.xml.preferences_drive)
        val context = fragment.requireContext()
        authProvider = GoogleDriveAuthProvider(context)
        drivePrefs = DriveExportPreferences(context)

        authLauncher = fragment.registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { activityResult ->
            val data = activityResult.data
            if (activityResult.resultCode == Activity.RESULT_OK && data != null) {
                try {
                    val result = authProvider?.getResultFromIntent(data)
                    if (result != null) {
                        onAuthorizationGranted(result)
                    } else {
                        onAuthorizationFailed("Authorization canceled.")
                    }
                } catch (e: Exception) {
                    onAuthorizationFailed(e.message ?: "Authorization failed.")
                }
            } else {
                onAuthorizationFailed("Authorization canceled.")
            }
        }
    }

    fun onResume(sharedPrefs: SharedPreferences?) {
        if (sharedPrefs != null && drivePrefs == null) {
            drivePrefs = DriveExportPreferences(sharedPrefs)
        }
        refreshSummaries()
    }

    fun onPause() {
        // Summaries refresh automatically on next onResume or preference change.
    }

    fun onPreferenceTreeClick(preference: Preference): Boolean {
        val f = fragment ?: return false
        val prefs = drivePrefs ?: return false
        return when (preference.key) {
            DriveExportConstants.PREF_ACCOUNT -> {
                if (prefs.isConnected && !prefs.isAuthRequired) {
                    confirmDisconnect(f)
                } else {
                    startAuthorization(enableAfterSuccess = prefs.isEnabled)
                }
                true
            }
            DriveExportConstants.PREF_STATUS -> {
                if (!prefs.isConnected || prefs.isAuthRequired) {
                    showToast(f, f.getString(R.string.drive_export_connect_first))
                    startAuthorization(enableAfterSuccess = prefs.isEnabled)
                } else {
                    DriveExportScheduler.enqueueImmediateExport(f.requireContext(), forceUpload = true)
                    preference.summary = f.getString(R.string.drive_export_status_queued)
                }
                true
            }
            else -> false
        }
    }

    fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        val f = fragment ?: return
        val prefs = drivePrefs ?: return
        if (!f.isAdded) return

        when (key) {
            DriveExportConstants.PREF_ENABLED -> {
                if (isUpdatingToggle) return
                if (prefs.isEnabled) {
                    if (prefs.isConnected && !prefs.isAuthRequired) {
                        DriveExportScheduler.syncSchedule(f.requireContext())
                    } else {
                        startAuthorization(enableAfterSuccess = true)
                    }
                } else {
                    DriveExportScheduler.cancel(f.requireContext())
                }
                refreshSummaries()
            }
            DriveExportConstants.PREF_WIFI_ONLY,
            DriveExportConstants.PREF_CHARGING_ONLY -> {
                if (prefs.isEnabled && prefs.isConnected) {
                    DriveExportScheduler.syncSchedule(f.requireContext())
                }
            }
            DriveExportConstants.PREF_CONNECTED,
            DriveExportConstants.PREF_ACCOUNT_EMAIL,
            DriveExportConstants.PREF_AUTH_REQUIRED,
            DriveExportConstants.PREF_LAST_SUCCESS_AT,
            DriveExportConstants.PREF_LAST_SKIPPED_AT,
            DriveExportConstants.PREF_LAST_ERROR,
            DriveExportConstants.PREF_LAST_ERROR_AT -> refreshSummaries()
        }
    }

    private fun startAuthorization(enableAfterSuccess: Boolean) {
        val f = fragment ?: return
        val provider = authProvider ?: return
        enableAfterAuth = enableAfterSuccess
        provider.requestInteractiveAuthorization(
            accountEmail = drivePrefs?.accountEmail,
            onAuthorized = ::onAuthorizationGranted,
            onResolutionRequired = { intentSender ->
                val request = IntentSenderRequest.Builder(intentSender).build()
                authLauncher?.launch(request)
            },
            onError = { e ->
                onAuthorizationFailed(e.message ?: "Authorization error.")
            }
        )
        if (!f.isAdded) return
    }

    private fun onAuthorizationGranted(result: AuthorizationResult) {
        val f = fragment ?: return
        val prefs = drivePrefs ?: return
        val email = result.toGoogleSignInAccount()?.email
        prefs.recordConnected(email)
        if (enableAfterAuth) {
            isUpdatingToggle = true
            setEnabledSwitch(true)
            prefs.isEnabled = true
            isUpdatingToggle = false
        }
        enableAfterAuth = false
        if (!f.isAdded) return
        DriveExportScheduler.syncSchedule(f.requireContext())
        refreshSummaries()
    }

    private fun onAuthorizationFailed(message: String) {
        val f = fragment ?: return
        val prefs = drivePrefs ?: return
        if (enableAfterAuth) {
            isUpdatingToggle = true
            setEnabledSwitch(false)
            prefs.isEnabled = false
            isUpdatingToggle = false
            if (f.isAdded) {
                DriveExportScheduler.cancel(f.requireContext())
            }
        }
        enableAfterAuth = false
        if (f.isAdded) {
            showToast(f, f.getString(R.string.drive_export_auth_failed, message))
            refreshSummaries()
        }
    }

    private fun confirmDisconnect(f: PreferenceFragmentCompat) {
        AlertDialog.Builder(f.requireContext())
            .setTitle(R.string.drive_export_disconnect_title)
            .setMessage(R.string.drive_export_disconnect_message)
            .setPositiveButton(R.string.drive_export_disconnect_confirm) { _, _ ->
                drivePrefs?.clearConnection()
                setEnabledSwitch(false)
                DriveExportScheduler.cancel(f.requireContext())
                refreshSummaries()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun setEnabledSwitch(enabled: Boolean) {
        val switchPref = fragment?.findPreference(DriveExportConstants.PREF_ENABLED)
            as? SwitchPreferenceCompat ?: return
        val wasUpdating = isUpdatingToggle
        isUpdatingToggle = true
        switchPref.isChecked = enabled
        isUpdatingToggle = wasUpdating
    }

    private fun refreshSummaries() {
        val f = fragment ?: return
        if (!f.isAdded) return
        val prefs = drivePrefs ?: return

        val accountPref = f.findPreference(DriveExportConstants.PREF_ACCOUNT)
        if (accountPref != null) {
            accountPref.summary = when {
                !prefs.isConnected -> f.getString(R.string.drive_export_account_not_connected)
                prefs.isAuthRequired -> f.getString(R.string.drive_export_account_auth_required)
                !prefs.accountEmail.isNullOrBlank() -> f.getString(
                    R.string.drive_export_account_connected_email,
                    prefs.accountEmail
                )
                else -> f.getString(R.string.drive_export_account_connected)
            }
        }

        val statusPref = f.findPreference(DriveExportConstants.PREF_STATUS)
        if (statusPref != null) {
            val lastError = prefs.lastError
            val lastErrorAt = prefs.lastErrorAt
            val lastSuccessAt = prefs.lastSuccessAt
            val lastSkippedAt = prefs.lastSkippedAt
            statusPref.summary = when {
                !lastError.isNullOrBlank() && lastErrorAt >= lastSuccessAt -> {
                    val errTime = formatTimestamp(lastErrorAt)
                    if (lastSuccessAt > 0L) {
                        f.getString(
                            R.string.drive_export_status_error_with_success,
                            errTime,
                            lastError,
                            formatTimestamp(lastSuccessAt)
                        )
                    } else {
                        f.getString(R.string.drive_export_status_error, errTime, lastError)
                    }
                }
                lastSkippedAt > lastSuccessAt && lastSuccessAt > 0L -> {
                    f.getString(
                        R.string.drive_export_status_skipped,
                        formatTimestamp(lastSuccessAt),
                        formatTimestamp(lastSkippedAt)
                    )
                }
                lastSuccessAt > 0L -> {
                    f.getString(R.string.drive_export_status_success, formatTimestamp(lastSuccessAt))
                }
                else -> f.getString(R.string.drive_export_status_never)
            }
        }
    }

    private fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return ""
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(millis))
    }

    private fun showToast(f: PreferenceFragmentCompat, message: String) {
        Toast.makeText(f.requireContext(), message, Toast.LENGTH_LONG).show()
    }
}
