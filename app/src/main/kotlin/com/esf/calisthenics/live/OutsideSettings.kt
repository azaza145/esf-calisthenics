package com.esf.calisthenics.live

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfColors

/** Settings: the workout on the lock screen, and the widget. */
@Composable
fun OutsideSettings(c: AppContainer) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(c.outside.onLockScreen && c.outside.allowed) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLockScreenQuestion(c) { yes -> on = yes; refused = !yes }
    Text("Lock screen", fontWeight = FontWeight.Bold)
    Text("During a workout: the exercise, the rest and the button for the next step. Never outside a workout, and without a sound.", color = EsfColors.TextMuted, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(on, { c.outside.onLockScreen = true; ask() }, label = { Text("On") })
        FilterChip(!on, { on = false; refused = false; c.outside.onLockScreen = false }, label = { Text("Off") })
    }
    if (refused) TextButton(onClick = {
        runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }) { Text("Notifications are off for ESF. Open the phone's settings", color = EsfColors.Cyan) }
    Text("Home screen widget", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    Text("Today's workout in one tap, and an athlete that fills up with every training day.", color = EsfColors.TextMuted, fontSize = 13.sp)
    val widgets = remember { AppWidgetManager.getInstance(context)?.takeIf { it.isRequestPinAppWidgetSupported } }
    if (widgets != null) OutlinedButton(onClick = { widgets.requestPinAppWidget(ComponentName(context, TodayWidget::class.java), null, null) }, modifier = Modifier.fillMaxWidth()) { Text("Add the widget") }
    else Text("Hold a free spot on your home screen, then choose Widgets and ESF.", fontSize = 13.sp)
}
