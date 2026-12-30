package com.example.simplelauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.Settings
import android.view.View
import android.widget.Toast

object ControlCenter {
    private var torchOn = false

    /** Tracks the torch so the toggle stays right if another app changes it. */
    val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchOn = enabled
        }
    }

    fun show(activity: Activity, openSettings: () -> Unit) {
        val view = activity.layoutInflater.inflate(R.layout.control_center, null)
        val dialog = AlertDialog.Builder(activity).setView(view).create()
        fun link(id: Int, action: String) = view.findViewById<View>(id).setOnClickListener {
            dialog.dismiss()
            try {
                activity.startActivity(Intent(action))
            } catch (e: Exception) {
                activity.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
        view.findViewById<View>(R.id.launcher).setOnClickListener {
            dialog.dismiss()
            openSettings()
        }
        link(R.id.wifi, Settings.ACTION_WIFI_SETTINGS)
        link(R.id.bluetooth, Settings.ACTION_BLUETOOTH_SETTINGS)
        link(R.id.display, Settings.ACTION_DISPLAY_SETTINGS)
        view.findViewById<View>(R.id.torch).setOnClickListener {
            try {
                val cameras = activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cameras.cameraIdList.first {
                    cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                cameras.setTorchMode(id, !torchOn)
            } catch (e: Exception) {
                Toast.makeText(activity, "Flashlight unavailable", Toast.LENGTH_SHORT).show()
            }
        }
        dialog.window?.setBackgroundDrawable(ColorDrawable(0))
        dialog.show()
    }
}
