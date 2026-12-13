package com.lloyd.wellspring.update

import android.app.Activity
import android.content.Intent
import android.util.Log
import com.huawei.hms.jos.JosApps
import com.huawei.updatesdk.service.appmgr.bean.ApkUpgradeInfo
import com.huawei.updatesdk.service.otaupdate.CheckUpdateCallBack
import com.huawei.updatesdk.service.otaupdate.UpdateKey

/**
 * Manager for handling application update checks via Huawei Mobile Services (HMS).
 */
object UpdateManager {
    private const val TAG = "UpdateManager"

    /**
     * Checks for application updates using the Huawei AppUpdateClient.
     * If an update is available, it shows a system dialog to the user.
     *
     * @param activity The host activity used to show the update dialog.
     */
    fun checkForUpdates(activity: Activity) {
        Log.d(TAG, "Checking for Huawei updates...")

        val updateClient = JosApps.getAppUpdateClient(activity)
        updateClient.checkAppUpdate(activity, object : CheckUpdateCallBack {
            override fun onUpdateInfo(intent: Intent?) {
                if (intent != null) {
                    val status = intent.getIntExtra(UpdateKey.STATUS, -1)
                    val info = intent.getSerializableExtra(UpdateKey.INFO) as? ApkUpgradeInfo
                    Log.d(TAG, "onUpdateInfo: status=$status, info=$info")
                    if (info != null) {
                        // showUpdateDialog: shows the update dialog provided by Huawei AppGallery.
                        // The third parameter (false) indicates this is not a forced update.
                        updateClient.showUpdateDialog(activity, info, false)
                    }
                }
            }

            override fun onMarketInstallInfo(intent: Intent?) {
                Log.d(TAG, "onMarketInstallInfo")
            }

            override fun onMarketStoreError(errorCode: Int) {
                Log.e(TAG, "onMarketStoreError: $errorCode")
            }

            override fun onUpdateStoreError(errorCode: Int) {
                Log.e(TAG, "onUpdateStoreError: $errorCode")
            }
        })
    }
}
