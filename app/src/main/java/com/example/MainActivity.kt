package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.notifications.NearbyAlertNotifier
import com.example.ui.PantryMainShell
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.PantrySwapTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {

    private var deepLinkOfferId by mutableStateOf<String?>(null)
    private var deepLinkExchangeId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntentExtras(intent)
        setContent {
            PantrySwapTheme {
                AppContent(
                    deepLinkOfferId = deepLinkOfferId,
                    deepLinkExchangeId = deepLinkExchangeId,
                    onConsumeDeepLinks = {
                        deepLinkOfferId = null
                        deepLinkExchangeId = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentExtras(intent)
    }

    private fun handleIntentExtras(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(NearbyAlertNotifier.EXTRA_OFFER_ID)?.takeIf { it.isNotBlank() }?.let {
            deepLinkOfferId = it
        }
        intent.getStringExtra(NearbyAlertNotifier.EXTRA_EXCHANGE_ID)?.takeIf { it.isNotBlank() }?.let {
            deepLinkExchangeId = it
        }
    }
}

@Composable
fun AppContent(
    deepLinkOfferId: String?,
    deepLinkExchangeId: String?,
    onConsumeDeepLinks: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            PantryMainShell(
                currentUserId = user.uid,
                deepLinkOfferId = deepLinkOfferId,
                deepLinkExchangeId = deepLinkExchangeId,
                onConsumeDeepLinks = onConsumeDeepLinks
            )
        }
    }
}
