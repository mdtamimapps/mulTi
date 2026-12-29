package com.example.multiaichat

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AccountProfile(
    val id: String,
    val name: String,
    val url: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                MultiAccountChatApp()
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MultiAccountChatApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ai_profiles", Context.MODE_PRIVATE) }

    // ডিফল্ট ২টি অ্যাকাউন্ট
    var accounts by remember {
        mutableStateOf(loadAccounts(prefs).ifEmpty {
            listOf(
                AccountProfile("chatgpt_1_" + UUID.randomUUID(), "ChatGPT #1", "https://chatgpt.com"),
                AccountProfile("claude_1_" + UUID.randomUUID(), "Claude #1", "https://claude.ai")
            )
        })
    }
    var selectedAccount by remember { mutableStateOf(accounts.first()) }
    var splitMode by remember { mutableStateOf(false) }
    var secondAccount by remember { mutableStateOf(accounts.getOrElse(1) { accounts.first() }) }
    var showAddDialog by remember { mutableStateOf(false) }

    // অ্যাকাউন্ট সেভ করা
    fun saveAccounts(list: List<AccountProfile>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("name", it.name)
                put("url", it.url)
            })
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // টপ বার
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1E1E2E))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🤖 Multi-AI", color = Color.White, modifier = Modifier.weight(1f))
            Button(onClick = { splitMode = !splitMode }) {
                Text(if (splitMode) "Single" else "Split (2)")
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { showAddDialog = true }) {
                Text("+ আইডি")
            }
        }

        // অ্যাকাউন্ট সুইচার ট্যাব
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(accounts) { acc ->
                val isSelected = acc.id == selectedAccount.id || (splitMode && acc.id == secondAccount.id)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) Color(0xFF4CAF50) else Color(0xFF333344),
                    modifier = Modifier.clickable {
                        if (!splitMode) {
                            selectedAccount = acc
                        } else {
                            secondAccount = acc
                        }
                    }
                ) {
                    Text(
                        text = acc.name,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // মূল ব্রাউজার ভিউ (Split বা Single)
        if (!splitMode) {
            ProfileWebView(
                profile = selectedAccount,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            Column(modifier = Modifier.weight(1f)) {
                ProfileWebView(
                    profile = selectedAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                HorizontalDivider(thickness = 2.dp, color = Color.Gray)
                ProfileWebView(
                    profile = secondAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }

    // নতুন আইডি যোগ করার ডায়ালগ
    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var service by remember { mutableStateOf("ChatGPT") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("নতুন AI অ্যাকাউন্ট প্রোফাইল") },
            text = {
                Column {
                    Row {
                        FilterChip(
                            selected = service == "ChatGPT",
                            onClick = { service = "ChatGPT" },
                            label = { Text("ChatGPT") }
                        )
                        Spacer(Modifier.width(8.dp))
                        FilterChip(
                            selected = service == "Claude",
                            onClick = { service = "Claude" },
                            label = { Text("Claude") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("আইডির নাম (যেমন: ID 2)") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val url = if (service == "ChatGPT") "https://chatgpt.com" else "https://claude.ai"
                    val profileId = "${service.lowercase()}_${UUID.randomUUID()}"
                    val newAcc = AccountProfile(profileId, name.ifBlank { "$service #${accounts.size + 1}" }, url)
                    accounts = accounts + newAcc
                    saveAccounts(accounts)
                    selectedAccount = newAcc
                    showAddDialog = false
                }) { Text("যোগ করুন") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("বাতিল") }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ProfileWebView(profile: AccountProfile, modifier: Modifier = Modifier) {
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    webViewClient = WebViewClient()

                    // 🔑 মূল ম্যাজিক: প্রতিটি অ্যাকাউন্টের জন্য আলাদা WebView প্রোফাইল
                    try {
                        WebViewCompat.setProfile(this, profile.id)
                    } catch (e: Exception) {
                        errorMsg = "আপনার ফোনের WebView 110+ সাপোর্ট করছে না: ${e.message}"
                    }
                    loadUrl(profile.url)
                }
            },
            update = { webView ->
                if (webView.url != profile.url && webView.url == null) {
                    webView.loadUrl(profile.url)
                }
            }
        )

        errorMsg?.let {
            Text(
                text = it,
                color = Color.Red,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.White)
                    .padding(12.dp)
            )
        }
    }
}

fun loadAccounts(prefs: android.content.SharedPreferences): List<AccountProfile> {
    val str = prefs.getString("list", null) ?: return emptyList()
    val arr = JSONArray(str)
    val list = mutableListOf<AccountProfile>()
    for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        list.add(AccountProfile(obj.getString("id"), obj.getString("name"), obj.getString("url")))
    }
    return list
}
