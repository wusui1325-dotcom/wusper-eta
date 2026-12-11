package com.wusper.eta.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

object PlayUpdate {
    var available by mutableStateOf(false)
        private set
    var dismissed by mutableStateOf(false)
        private set

    val showBanner: Boolean get() = available && !dismissed

    fun dismiss() {
        dismissed = true
    }

    suspend fun check(context: Context) = withContext(Dispatchers.IO) {
        if (dismissed) return@withContext
        try {
            val mgr = AppUpdateManagerFactory.create(context.applicationContext)
            val info: AppUpdateInfo? = suspendCancellableCoroutine { cont ->
                mgr.appUpdateInfo
                    .addOnSuccessListener { value -> cont.resume(value) }
                    .addOnFailureListener { cont.resume(null) }
            }
            available = info?.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
        } catch (_: Exception) {
            available = false
        }
    }

    fun openUpdate(activity: Activity) {
        try {
            val mgr = AppUpdateManagerFactory.create(activity)
            mgr.appUpdateInfo
                .addOnSuccessListener { info ->
                    if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                    ) {
                        try {
                            mgr.startUpdateFlow(
                                info,
                                activity,
                                AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build(),
                            )
                            return@addOnSuccessListener
                        } catch (_: Exception) {
                        }
                    }
                    openStore(activity)
                }
                .addOnFailureListener { openStore(activity) }
        } catch (_: Exception) {
            openStore(activity)
        }
    }

    private fun openStore(context: Context) {
        val id = context.packageName
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$id"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
