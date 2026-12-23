package com.devxrohan.smusic.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** Inspect an APK copied to app-private storage before offering it to the installer. */
object ApkUpdateVerifier {
    @Suppress("DEPRECATION")
    fun verify(context: Context, apk: File, expectedVersion: Long): Boolean = runCatching {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName, flags)
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return false
        UpdateTrustPolicy.accepts(
            installed.packageName, version(installed), signers(installed),
            archive.packageName, version(archive), signers(archive), expectedVersion
        )
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun version(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures?.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }?.toSet().orEmpty()
    }
}
