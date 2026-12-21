package io.github.tehcmanmax.stateris.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.tehcmanmax.stateris.MainActivity
import io.github.tehcmanmax.stateris.R
import io.github.tehcmanmax.stateris.data.repository.InflowNotificationEvent
import io.github.tehcmanmax.stateris.data.repository.TriggeredAlertEvent
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.AlertCondition
import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {
    const val CHANNEL_WALLET_INFLOWS = "stateris_wallet_inflows"
    const val CHANNEL_PRICE_ALERTS = "stateris_price_alerts"

    private val nextInflowId = AtomicInteger(10_000)

    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val inflowChannel = NotificationChannel(
            CHANNEL_WALLET_INFLOWS,
            "Wallet Inflows",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when incoming crypto deposits are detected in tracked wallets."
        }
        val priceChannel = NotificationChannel(
            CHANNEL_PRICE_ALERTS,
            "Price Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when watched or held assets hit your target price or 24h move."
        }
        manager.createNotificationChannel(inflowChannel)
        manager.createNotificationChannel(priceChannel)
    }

    fun notifyInflow(
        context: Context,
        event: InflowNotificationEvent,
        @Suppress("UNUSED_PARAMETER") id: Int = 0,
        discreet: Boolean = false
    ) {
        if (!canPostNotifications(context)) return
        val title: String
        val body: String
        if (discreet) {
            title = "New wallet activity detected"
            body = "Open Stateris to view details"
        } else {
            val qtyStr = NumberFormatter.formatQuantity(event.amount, event.symbol)
            val valStr = if (event.valueUsd > 0.0) {
                " (${NumberFormatter.formatMoney(event.valueUsd, DisplayCurrency.USD, 1.0)})"
            } else ""
            title = "+$qtyStr received$valStr"
            body = "Detected in ${event.walletLabel} · ${event.chain.displayName} — added to portfolio"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_WALLET_INFLOWS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(launchIntent(context))
            .build()
        val notificationId = 10_000 + (nextInflowId.getAndIncrement() and 0x7FFFFFFF) % 10_000
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun notifyPriceAlert(
        context: Context,
        event: TriggeredAlertEvent,
        discreet: Boolean = false
    ) {
        if (!canPostNotifications(context)) return
        val title: String
        val body: String
        if (discreet) {
            title = "Price alert triggered"
            body = "A watched asset hit your target"
        } else {
            val priceStr = NumberFormatter.formatPrice(event.currentPriceUsd, DisplayCurrency.USD, 1.0)
            title = when (event.condition) {
                AlertCondition.ABOVE -> "${event.symbol} reached $priceStr"
                AlertCondition.BELOW -> "${event.symbol} dropped to $priceStr"
                AlertCondition.CHANGE_24H_UP -> "${event.symbol} up ${NumberFormatter.formatPercent(event.change24hPct)}"
                AlertCondition.CHANGE_24H_DOWN -> "${event.symbol} down ${NumberFormatter.formatPercent(event.change24hPct)}"
            }
            body = "${event.assetName} triggered your alert (${event.condition.label}). Current price: $priceStr"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_PRICE_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(launchIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(20_000 + event.alertId.toInt(), notification)
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun launchIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
