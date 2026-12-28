package com.mivqo.admin

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private val MivqoGreen = Color(0xFF16834A)
private val DeepGreen = Color(0xFF14251C)
private const val ADMIN_URL = "https://mivqo.github.io/admin.html"
private const val ORDERS_URL = "https://mivqo.github.io/orders.html"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = MivqoGreen,
                    onPrimary = Color.White,
                    secondary = DeepGreen,
                    background = Color(0xFFF5F8F5),
                    surface = Color.White
                )
            ) {
                MivqoApp()
            }
        }
    }
}

@Composable
private fun MivqoApp() {
    var selectedUrl by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val title = if (selectedUrl == ORDERS_URL) "Order Dashboard" else "Admin Dashboard"

    BackHandler(enabled = selectedUrl != null) {
        selectedUrl = null
    }

    if (selectedUrl == null) {
        WelcomeScreen(
            onAdmin = { selectedUrl = ADMIN_URL },
            onOrders = { selectedUrl = ORDERS_URL }
        )
    } else {
        Column(Modifier.fillMaxSize().background(Color.White)) {
            Surface(color = DeepGreen) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedUrl = null }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back to MIVQO menu", tint = Color.White)
                    }
                    Text(
                        title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { webView?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
                    }
                }
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val uri = request.url
                                if (uri.host == "mivqo.github.io") return false
                                return try {
                                    view.context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    true
                                } catch (_: Exception) {
                                    true
                                }
                            }
                        }
                        webView = this
                    }
                },
                update = { view ->
                    if (view.tag != selectedUrl) {
                        view.tag = selectedUrl
                        view.loadUrl(selectedUrl!!)
                    }
                }
            )
        }
    }
}

@Composable
private fun WelcomeScreen(onAdmin: () -> Unit, onOrders: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color(0xFFF5F8F5)).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("MIVQO®", color = MivqoGreen, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
        Text(
            "MORE THAN JUST SHOPPING",
            color = Color.Gray,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(12.dp))
        Text("Welcome back", color = DeepGreen, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Choose the workspace you want to open.", color = Color.Gray, modifier = Modifier.padding(top = 5.dp, bottom = 24.dp))
        WorkspaceCard("Admin Dashboard", "Products, categories, performance and store settings", "▦", onAdmin)
        Spacer(Modifier.height(14.dp))
        WorkspaceCard("Order Dashboard", "New orders, all orders, returns and customer updates", "▤", onOrders)
        Spacer(Modifier.height(30.dp))
        Text(
            "Your existing MIVQO website dashboards open here with the same tools and design.",
            color = Color.Gray,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun WorkspaceCard(title: String, subtitle: String, symbol: String, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = Color(0xFFE5F2E9),
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(symbol, color = MivqoGreen, style = MaterialTheme.typography.headlineMedium)
                }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, color = DeepGreen, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
            Text("›", color = MivqoGreen, style = MaterialTheme.typography.headlineLarge)
        }
    }
}
