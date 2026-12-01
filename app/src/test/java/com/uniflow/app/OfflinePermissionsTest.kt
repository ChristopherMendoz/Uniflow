package com.uniflow.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Regresión (#58): UniFlow funciona sin conexión porque no puede usar la red. Si alguien añade un
 * permiso de red al manifiesto, esta prueba falla y obliga a revisarlo contra `PROJECT_DEFINITION` §13.
 */
@RunWith(AndroidJUnit4::class)
class OfflinePermissionsTest {

    @Test
    fun laAppNoDeclaraPermisosDeRed() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions?.toSet().orEmpty()

        listOf(
            Manifest.permission.INTERNET,
            Manifest.permission.ACCESS_NETWORK_STATE,
            Manifest.permission.ACCESS_WIFI_STATE,
        ).forEach { permission ->
            assertFalse("No debe declarar $permission", permission in requested)
        }
    }
}
