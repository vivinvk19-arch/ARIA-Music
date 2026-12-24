package com.devxrohan.smusic.utils

import java.io.File

/**
 * Legacy email-address-only cloud transport is intentionally disabled.
 * Use the account-authorized Google Drive playlist backup instead.
 * Retain the method signatures for compatibility with the original local backup flow.
 */
class CloudBackupClient {
    suspend fun checkBackupExists(email: String): Boolean = false
    suspend fun uploadBackup(email: String, name: String, backupFile: File): Boolean = false
    suspend fun downloadBackup(email: String, destFile: File): Boolean = false
}
