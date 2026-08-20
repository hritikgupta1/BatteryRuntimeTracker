package com.hritik.batteryruntimetracker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BatteryMonitorService : Service() {

    private val scope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var dao: BatterySessionDao

    private var receiverRegistered = false

    private val batteryReceiver =
        object : BroadcastReceiver() {

            override fun onReceive(
                context: Context,
                intent: Intent
            ) {

                if (intent.action != Intent.ACTION_BATTERY_CHANGED) {
                    return
                }

                val level =
                    intent.getIntExtra(
                        BatteryManager.EXTRA_LEVEL,
                        -1
                    )

                val scale =
                    intent.getIntExtra(
                        BatteryManager.EXTRA_SCALE,
                        100
                    )

                val status =
                    intent.getIntExtra(
                        BatteryManager.EXTRA_STATUS,
                        -1
                    )

                val plugged =
                    intent.getIntExtra(
                        BatteryManager.EXTRA_PLUGGED,
                        0
                    )

                if (level < 0) {
                    return
                }

                val percent =
                    (level * 100 / scale.coerceAtLeast(1))

                scope.launch {

                    processBattery(
                        percent = percent,
                        status = status,
                        plugged = plugged
                    )
                }
            }
        }


    // ========================================================
    // SERVICE START
    // ========================================================

    override fun onCreate() {

        super.onCreate()

        dao =
            BatteryDatabase
                .get(this)
                .sessionDao()

        createNotificationChannel()

        registerReceiver(
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        receiverRegistered = true

        startForeground(
            NOTIFICATION_ID,
            buildNotification(
                "Waiting for 100% charge"
            )
        )
    }


    // ========================================================
    // BATTERY PROCESSING
    // ========================================================

    private suspend fun processBattery(
        percent: Int,
        status: Int,
        plugged: Int
    ) {

        val prefs =
            getSharedPreferences(
                PREFS,
                MODE_PRIVATE
            )


        // ----------------------------------------------------
        // Is charger connected?
        // ----------------------------------------------------

        val isPlugged =
            plugged != 0 ||
                    status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL


        // ----------------------------------------------------
        // Is a runtime session already running?
        // ----------------------------------------------------

        val active =
            dao.getActive()


        // ====================================================
        // NO ACTIVE SESSION
        // ====================================================

        if (active == null) {

            // ------------------------------------------------
            // STEP 1:
            // Phone has reached 100% while charging.
            //
            // We only remember this.
            // We DON'T start the timer yet.
            // ------------------------------------------------

            if (
                percent >= 100 &&
                isPlugged
            ) {

                prefs.edit()
                    .putBoolean(
                        KEY_FULL_CHARGED,
                        true
                    )
                    .apply()
            }


            // ------------------------------------------------
            // STEP 2:
            // Check whether the phone was previously at 100%
            // and is now unplugged.
            // ------------------------------------------------

            val fullCharged =
                prefs.getBoolean(
                    KEY_FULL_CHARGED,
                    false
                )


            if (
                fullCharged &&
                !isPlugged
            ) {

                // --------------------------------------------
                // START NEW RUNTIME SESSION
                // --------------------------------------------

                dao.insert(

                    BatterySession(

                        startTime =
                            System.currentTimeMillis(),

                        endTime = null,

                        startBattery =
                            percent,

                        endBattery = null,

                        completed = false
                    )
                )


                // --------------------------------------------
                // Clear the "100% reached" flag.
                // --------------------------------------------

                prefs.edit()
                    .putBoolean(
                        KEY_FULL_CHARGED,
                        false
                    )
                    .apply()
            }
        }


        // ====================================================
        // ACTIVE SESSION
        // ====================================================

        else {

            // ------------------------------------------------
            // Battery reached practical endpoint.
            // ------------------------------------------------

            if (
                percent <= END_BATTERY_PERCENT
            ) {

                dao.update(

                    active.copy(

                        endTime =
                            System.currentTimeMillis(),

                        endBattery =
                            percent,

                        completed = true
                    )
                )
            }
        }


        // ====================================================
        // UPDATE NOTIFICATION
        // ====================================================

        val currentActive =
            dao.getActive()


        val message =

            if (currentActive == null) {

                if (
                    prefs.getBoolean(
                        KEY_FULL_CHARGED,
                        false
                    )
                ) {

                    "100% reached — unplug to start timer"

                } else {

                    "Waiting for 100% charge"
                }

            } else {

                "Runtime session in progress"
            }


        getSystemService(
            NotificationManager::class.java
        ).notify(

            NOTIFICATION_ID,

            buildNotification(message)
        )
    }


    // ========================================================
    // NOTIFICATION
    // ========================================================

    private fun buildNotification(
        text: String
    ): Notification {

        return NotificationCompat.Builder(
            this,
            CHANNEL_ID
        )

            .setContentTitle(
                "Battery Runtime Tracker"
            )

            .setContentText(text)

            .setSmallIcon(
                android.R.drawable.ic_lock_idle_charging
            )

            .setOngoing(true)

            .setPriority(
                NotificationCompat.PRIORITY_LOW
            )

            .build()
    }


    // ========================================================
    // NOTIFICATION CHANNEL
    // ========================================================

    private fun createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val channel =
                NotificationChannel(

                    CHANNEL_ID,

                    "Battery monitoring",

                    NotificationManager.IMPORTANCE_LOW
                )

            channel.description =
                "Monitors battery charging and runtime"

            getSystemService(
                NotificationManager::class.java
            ).createNotificationChannel(channel)
        }
    }


    // ========================================================
    // SERVICE DESTROY
    // ========================================================

    override fun onDestroy() {

        if (receiverRegistered) {

            unregisterReceiver(
                batteryReceiver
            )

            receiverRegistered = false
        }

        scope.cancel()

        super.onDestroy()
    }


    // ========================================================
    // BIND
    // ========================================================

    override fun onBind(
        intent: Intent?
    ): IBinder? {

        return null
    }


    // ========================================================
    // CONSTANTS
    // ========================================================

    companion object {

        const val CHANNEL_ID =
            "battery_monitor"

        const val NOTIFICATION_ID =
            1001

        const val END_BATTERY_PERCENT =
            1

        const val PREFS =
            "tracker_prefs"

        const val KEY_FULL_CHARGED =
            "full_charged"
    }
}