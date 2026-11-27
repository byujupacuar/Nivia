package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.example.data.reminder.MovementReminderScheduler
import com.example.ui.SaldoApp

class MainActivity : ComponentActivity() {

    private var openAddTransactionSignal by mutableIntStateOf(0)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeReminderIntent(intent)
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            SaldoApp(
                widthSizeClass = windowSizeClass.widthSizeClass,
                openAddTransactionSignal = openAddTransactionSignal
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeReminderIntent(intent)
    }

    private fun consumeReminderIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(MovementReminderScheduler.EXTRA_OPEN_NEW_TRANSACTION, false) == true) {
            intent.removeExtra(MovementReminderScheduler.EXTRA_OPEN_NEW_TRANSACTION)
            openAddTransactionSignal += 1
        }
    }
}
