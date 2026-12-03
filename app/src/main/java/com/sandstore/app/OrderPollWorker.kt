package com.sandstore.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.Constraints
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/* WebView has no Web Push and FCM would need a Firebase account, so order
   stage notifications are local: poll the store API with the customer's
   token and notify when an order's status changes. */
class OrderPollWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    companion object {
        const val CHANNEL_ID = "orders"
        const val WORK_NAME = "sand-order-poll"
        const val PREFS = "sand_app"
        const val KEY_TOKEN = "token"
        const val KEY_STATES = "order_states"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<OrderPollWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "إشعارات الطلبات", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "تحديثات حالة طلباتك من سند"
                }
            )
        }
    }

    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)
        if (token.isNullOrBlank()) return Result.success()
        val body = fetchOrders(token)
        if (body == "401") { prefs.edit().remove(KEY_TOKEN).apply(); return Result.success() }
        if (body == null) return Result.retry()
        return try {
            val orders = JSONArray(body)
            val fresh = JSONObject()
            val oldRaw = prefs.getString(KEY_STATES, null)
            val old = if (oldRaw != null) JSONObject(oldRaw) else null
            ensureChannel(applicationContext)
            for (i in 0 until orders.length()) {
                val o = orders.getJSONObject(i)
                val id = o.getString("id")
                val status = o.getString("status")
                val number = o.optInt("number", 0)
                fresh.put(id, status)
                if (old != null && old.has(id) && old.getString(id) != status) {
                    notifyStage(number, status)
                }
            }
            prefs.edit().putString(KEY_STATES, fresh.toString()).apply()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun fetchOrders(token: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BuildConfig.API_BASE_URL + "/api/orders").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Authorization", "Bearer $token")
            }
            val code = conn.responseCode
            if (code == 401) return "401"
            if (code != 200) return null
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun notifyStage(number: Int, status: String) {
        val label = StageNames.of(status)
        val open = Intent(applicationContext, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_URL, BuildConfig.ACCOUNT_URL)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext, number, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("سند")
            .setContentText("طلبك رقم $number — $label")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(1000 + number, n)
    }
}
