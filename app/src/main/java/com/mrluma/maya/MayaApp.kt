package com.mrluma.maya

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import com.mrluma.maya.data.*
import com.mrluma.maya.voice.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class MayaApp : Application() {
    lateinit var db: MayaDb
    lateinit var settings: Settings
    lateinit var secure: SecureStore
    lateinit var ai: AiClient
    lateinit var voice: VoiceManager
    lateinit var assistant: Assistant
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** Latest screen capture (set by ScreenCaptureService after the user consented). */
    val scanBitmap = MutableStateFlow<Bitmap?>(null)
    val scanBusy = MutableStateFlow(false)

    override fun onCreate() {
        super.onCreate()
        db = MayaDb.build(this); settings = Settings(this); secure = SecureStore(this); ai = AiClient()
        voice = VoiceManager(this); assistant = Assistant(this)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("maya_bg", "Background assistant", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("maya_reminders", "Reminders", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel("maya_scan", "Screen scan", NotificationManager.IMPORTANCE_LOW))
    }
}

val Context.app: MayaApp get() = applicationContext as MayaApp
