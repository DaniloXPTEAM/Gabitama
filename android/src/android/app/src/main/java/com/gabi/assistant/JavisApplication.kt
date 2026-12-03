package com.gabi.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.openminis.app.R

object JavisApplication {
    const val CHANNEL_VOICE = "javis_voice"
    const val CHANNEL_REMINDERS = "gabi_reminders"
    const val CHANNEL_COMPUTER = "gabi_computer_done"

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)

            val voiceChannel = NotificationChannel(
                CHANNEL_VOICE,
                context.getString(R.string.notification_channel_voice),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_voice_desc)
                setSound(null, null)
            }
            manager.createNotificationChannel(voiceChannel)

            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDERS,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.reminder_channel_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(reminderChannel)

            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_COMPUTER, "Computador da Gabi", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Avisa quando a Gabi termina ou para uma tarefa no computador"
                    enableVibration(true)
                }
            )
        }
    }
}
