package com.example.multiaichat

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.WebResourceRequest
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

data class AccountProfile(
    val id: String,
    val name: String,
    val url: String
)

// ✅ অনুমোদিত ডোমেইন (লগইন ও Cloudflare সহ)
private val ALLOWED_HOSTS = listOf(
    "chatgpt.com",
    "openai.com",
    "oaistatic.com",
    "oaiusercontent.com",
    "claude.ai",
    "anthropic.com",
    "gemini.google.com",
    "accounts.google.com",
    "google.com",
    "gstatic.com",
    "appleid.apple.com",
    "cloudflare.com",
    "challenges.cloudflare.com"
)

private fun isAllowedHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    return ALLOWED_HOSTS.any { allowed ->
        host == allowed || host.endsWith(".$allowed")
    }
}

// 🔐 PIN হ্যাশ (SHA-256 + Salt)
private fun hashPin(pin: String, salt: String): String {
    val md = MessageDigest.getInstance("SHA-256")
    val bytes = md.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}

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

    // 🔐 PIN স্টেট
    var pinSalt by remember { mutableStateOf(prefs.getString("pin_salt", "") ?: "") }
    var savedPinHash by remember { mutableStateOf(prefs.getString("pin_hash", "") ?: "") }

    if (pinSalt.isEmpty()) {
        pinSalt = UUID.randomUUID().toString()
        prefs.edit().putString("pin_salt", pinSalt).apply()
    }

    var unlocked by remember { mutableStateOf(savedPinHash.isEmpty()) }
    var pinInput by remember { mutableStateOf("") }

    // অ্যাকাউন্ট লিস্ট
    var accounts by remember {
        mutableStateOf(loadAccounts(prefs).ifEmpty {
            listOf(
                AccountProfile("chatgpt_" + UUID.randomUUID(), "ChatGPT #1", "https://chatgpt.com"),
                AccountProfile("claude_" + UUID.randomUUID(), "Claude #1", "https://claude.ai")
            )
        })
    }
    var selectedAccount by remember { mutableStateOf(accounts.first()) }
    var secondAccount by remember { mutableStateOf(accounts.getOrElse(1) { accounts.first() }) }
    var splitMode by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var webReloadKey by remember { mutableStateOf(0) }

    // --- 🔄 অটো-আপডেট স্টেট ---
    val scope = rememberCoroutineScope()
    var updateState by remember { mutableStateOf<UpdateDialogState>(UpdateDialogState.Hidden) }
    var latestBanner by remember { mutableStateOf<String?>(null) }
    val updater = remember { GitHubReleaseUpdater(owner = "mdtamimapps", repo = "mulTi") }

    LaunchedEffect(Unit) {
        val currentVersion = getAppVersion(context)
        updater.checkForUpdate(currentVersion).onSuccess { info ->
            if (info.hasUpdate && info.downloadUrl.isNotBlank()) {
                updateState = UpdateDialogState.Available(info)
            } else {
                latestBanner = "✅ Latest Version ($currentVersion) ব্যবহার করছেন"
            }
        }.onFailure {
            latestBanner = "ℹ️ Version: $currentVersion"
        }
    }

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

    // 🎨 কাস্টম থিম কালার
    val darkBg = Color(0xFF0F172A)
    val topBarColor = Color(0xFF1E293B)
    val accentColor = Color(0xFF38BDF8)
    val selectedTabColor = Color(0xFF22C55E)

    // 🔐 PIN লক স্ক্রিন
    if (!unlocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(darkBg)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "🔐 Multi AI Chat",
                    style = MaterialTheme.typography.headlineMedium,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(4) },
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("৪ ডিজিট PIN", color = Color.White) },
                    singleLine = true
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (hashPin(pinInput, pinSalt) == savedPinHash) {
                            unlocked = true
                            pinInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Text("Unlock", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(darkBg)
    ) {
        // টপ বার
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(topBarColor)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🤖 Multi AI",
                color = accentColor,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { webReloadKey++ }) { Text("🔄", fontSize = 18.sp) }
            TextButton(onClick = { splitMode = !splitMode }) {
                Text(if (splitMode) "Single" else "Split 2", color = Color.White)
            }
            TextButton(onClick = { showPinDialog = true }) { Text("PIN", color = Color.White) }
            TextButton(onClick = { showAddDialog = true }) { Text("+ আইডি", color = accentColor) }
        }

        // Latest Version ব্যানার
        latestBanner?.let { msg ->
            Text(
                text = msg,
                color = Color(0xFF86EFAC),
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF14532D))
                    .padding(vertical = 4.dp, horizontal = 12.dp)
            )
        }

        // অ্যাকাউন্ট ট্যাব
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
                    color = if (isSelected) selectedTabColor else Color(0xFF334155),
                    modifier = Modifier.clickable {
                        if (!splitMode) selectedAccount = acc
                        else secondAccount = acc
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

        // WebView এরিয়া
        if (!splitMode) {
            key(selectedAccount.id, webReloadKey) {
                ProfileWebView(
                    profile = selectedAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                key("top_${selectedAccount.id}", webReloadKey) {
                    ProfileWebView(
                        profile = selectedAccount,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
                HorizontalDivider(thickness = 2.dp, color = Color.Gray)
                key("bottom_${secondAccount.id}", webReloadKey) {
                    ProfileWebView(
                        profile = secondAccount,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        }
    }

    // নতুন আইডি যোগ করার ডায়ালগ
    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var service by remember { mutableStateOf("ChatGPT") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("নতুন AI আইডি") },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ChatGPT", "Claude", "Gemini").forEach { s ->
                            FilterChip(
                                selected = service == s,
                                onClick = { service = s },
                                label = { Text(s) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("নাম (যেমন: Claude 2)") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val url = when (service) {
                        "Claude" -> "https://claude.ai"
                        "Gemini" -> "https://gemini.google.com"
                        else -> "https://chatgpt.com"
                    }
                    val profileId = "${service.lowercase()}_${UUID.randomUUID()}"
                    val newAcc = AccountProfile(
                        profileId,
                        name.ifBlank { "$service #${accounts.size + 1}" },
                        url
                    )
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

    // PIN সেট ডায়ালগ
    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("PIN সেট করুন") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter { ch -> ch.isDigit() }.take(4) },
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("৪ ডিজিট PIN (খালি রাখলে লক বন্ধ)") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPin.isEmpty()) {
                        savedPinHash = ""
                        prefs.edit().remove("pin_hash").apply()
                    } else {
                        val hash = hashPin(newPin, pinSalt)
                        savedPinHash = hash
                        prefs.edit().putString("pin_hash", hash).apply()
                    }
                    showPinDialog = false
                }) { Text("সেভ") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("বাতিল") }
            }
        )
    }

    // আপডেট পপআপ ডায়ালগ
    when (val state = updateState) {
        is UpdateDialogState.Available -> {
            UpdateAvailableDialog(
                currentVersion = getAppVersion(context),
                update = state.update,
                onDismiss = { updateState = UpdateDialogState.Hidden },
                onDownload = {
                    scope.launch {
                        val info = state.update
                        updateState = UpdateDialogState.Downloading(info)
                        val result = updater.downloadApk(
                            context = context,
                            downloadUrl = info.downloadUrl,
                            fileName = "multi-ai-chat-update.apk"
                        ) { progress ->
                            updateState = UpdateDialogState.Downloading(
                                info,
                                (progress * (info.apkSizeBytes.takeIf { it > 0 } ?: 1)).toLong(),
                                info.apkSizeBytes.takeIf { it > 0 } ?: -1L
                            )
                        }
                        result.onSuccess { file ->
                            updateState = UpdateDialogState.Ready(info, file)
                        }.onFailure { e ->
                            updateState = UpdateDialogState.Failed(info, e.message ?: "ডাউনলোড ব্যর্থ")
                        }
                    }
                }
            )
        }
        is UpdateDialogState.Downloading,
        is UpdateDialogState.Ready,
        is UpdateDialogState.Failed -> {
            UpdateDownloadDialog(
                state = state,
                onDismiss = { updateState = UpdateDialogState.Hidden },
                onInstall = {
                    val readyState = state as? UpdateDialogState.Ready
                    if (readyState != null) {
                        updater.installApk(
                            context = context,
                            apkFile = readyState.apkFile,
                            fileProviderAuthority = "${context.packageName}.fileprovider"
                        )
                        updateState = UpdateDialogState.Hidden
                    }
                }
            )
        }
        else -> Unit
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ProfileWebView(profile: AccountProfile, modifier: Modifier = Modifier) {
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val url = request?.url ?: return false
                            val host = url.host

                            if (isAllowedHost(host)) {
                                return false
                            } else {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, url)
                                    ctx.startActivity(intent)
                                } catch (_: Exception) {}
                                return true
                            }
                        }
                    }

                    if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                        try {
                            val webProfile = ProfileStore.getInstance()
                                .getOrCreateProfile(profile.id)
                            WebViewCompat.setProfile(this, webProfile)
                        } catch (e: Exception) {
                            errorMsg = "WebView Multi-Profile সাপোর্ট করছে না: ${e.message}"
                        }
                    } else {
                        errorMsg = "আপনার ফোনের Android System WebView আপডেট করুন (110+)"
                    }

                    loadUrl(profile.url)
                }
            }
        )

        errorMsg?.let { msg ->
            Text(
                text = msg,
                color = Color.Red,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(Color.White)
                    .padding(8.dp)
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

// অ্যাপের বর্তমান ভার্সন বের করার ফাংশন
fun getAppVersion(context: Context): String {
    return try {
        val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        pInfo.versionName ?: "1.0"
    } catch (e: Exception) {
        "1.0"
    }
}
