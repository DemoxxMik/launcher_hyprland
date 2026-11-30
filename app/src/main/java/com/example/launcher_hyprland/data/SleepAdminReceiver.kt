package com.example.launcher_hyprland.data

import android.app.admin.DeviceAdminReceiver

/**
 * Administrateur d'appareil du minuteur de sommeil : vide, sa seule raison d'être est d'autoriser
 * `lockNow()`. Le seul droit demandé est `force-lock` (res/xml/sleep_admin.xml).
 */
class SleepAdminReceiver : DeviceAdminReceiver()
