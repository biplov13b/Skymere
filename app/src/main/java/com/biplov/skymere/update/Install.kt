package com.biplov.skymere.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PackageInfoFlags
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/** Hands a checked update to Android, which asks the user before it installs anything. */
object Install {
    /** What to ask Android for to learn who signed a file. Android 10 only looks into the file when the old kind of signature is asked for as well. */
    @Suppress("DEPRECATION") internal val signer get() = PackageManager.GET_SIGNING_CERTIFICATES or if (Build.VERSION.SDK_INT < 30) PackageManager.GET_SIGNATURES else 0
    /** Whether [file] is a newer build of this very app, signed with the same key. */
    fun fits(context: Context, file: File): Boolean {
        val pm = context.packageManager
        val own = if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(context.packageName, PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())) else @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val new = (if (Build.VERSION.SDK_INT >= 33) pm.getPackageArchiveInfo(file.path, PackageInfoFlags.of(signer.toLong())) else @Suppress("DEPRECATION") pm.getPackageArchiveInfo(file.path, signer)) ?: return false
        fun keys(i: PackageInfo) = i.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }?.toSet() ?: emptySet()
        return new.packageName == own.packageName && new.longVersionCode > own.longVersionCode && keys(new).any { it in keys(own) }
    }
    /** Android asks once whether this app may install updates. */
    fun allowed(context: Context) = context.packageManager.canRequestPackageInstalls()
    fun ask(context: Context) = start(context, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
    fun open(context: Context, file: File) = start(context, Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", file), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    private fun start(context: Context, i: Intent) = try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: ActivityNotFoundException) { false }
}
