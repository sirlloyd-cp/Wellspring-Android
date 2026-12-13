package com.lloyd.wellspring.util

import android.app.Application
import android.util.Log
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.huawei.hms.api.HuaweiApiAvailability
import com.huawei.hms.api.ConnectionResult as HmsConnectionResult

/**
 * Utility class for checking the availability of Google Mobile Services (GMS) and
 * Huawei Mobile Services (HMS) on the device.
 */
object HmsUtils {
    private const val TAG = "HmsUtils"

    /**
     * Checks if Google Play Services (GMS) are available on the device.
     */
    fun isGmsAvailable(application: Application): Boolean {
        val result = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(application)
        return result == ConnectionResult.SUCCESS
    }

    /**
     * Checks if Huawei Mobile Services (HMS) are available on the device.
     */
    fun isHmsAvailable(application: Application): Boolean {
        return try {
            val result = HuaweiApiAvailability.getInstance().isHuaweiMobileServicesAvailable(application)
            result == HmsConnectionResult.SUCCESS
        } catch (e: NoClassDefFoundError) {
            // This can happen if the HMS SDK is not included in the build or if the device
            // doesn't have HMS core installed at a system level that the SDK can detect.
            Log.e(TAG, "HuaweiApiAvailability not found", e)
            false
        }
    }
}
