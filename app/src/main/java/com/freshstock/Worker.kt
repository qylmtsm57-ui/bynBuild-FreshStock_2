package com.freshstock

import android.annotation.SuppressLint
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class FSApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val wm = WorkManager.getInstance(this)
        wm.enqueueUniquePeriodicWork("expiry", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ExpiryWorker>(12, TimeUnit.HOURS).build())
        wm.enqueueUniqueWork("expiry_now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ExpiryWorker>().build())
    }
}

class ExpiryWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val dao = DB.get(ctx).dao()
        val today = LocalDate.now().toEpochDay()
        val ps = dao.productsNow().associateBy { it.id }
        val nm = NotificationManagerCompat.from(ctx)
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder("exp", NotificationManagerCompat.IMPORTANCE_HIGH).setName("Expiry").build())
        val open = PendingIntent.getActivity(ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val days = ctx.getSharedPreferences("s", 0).getString("days", "30,15,7,3,0")!!
            .split(",").mapNotNull { it.trim().toIntOrNull() }.sorted().ifEmpty { listOf(0) }
        for (b in dao.liveBatches()) {
            val p = ps[b.productId] ?: continue
            val d = b.expiry - today
            val bucket = if (d < 0) "x" else days.firstOrNull { d <= it }?.toString() ?: continue
            val msg = if (d < 0) t("${p.name}: انتهت الصلاحية", "${p.name}: expired")
            else if (d == 0L) t("${p.name}: تنتهي الصلاحية اليوم", "${p.name}: expires today")
            else t("${p.name}: تنتهي بعد $d يوم", "${p.name}: expires in $d days")
            val key = "${b.id}:$bucket"
            if (dao.addN(Notif(uniq = key, productId = p.id, text = msg, time = System.currentTimeMillis())) != -1L
                && nm.areNotificationsEnabled()) {
                nm.notify(key.hashCode(), NotificationCompat.Builder(ctx, "exp")
                    .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("FreshStock")
                    .setContentText(msg).setContentIntent(open).setAutoCancel(true).build())
            }
        }
        return Result.success()
    }
}
