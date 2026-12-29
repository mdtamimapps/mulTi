// ... (আপনার আগের ইনপোর্টগুলোর সাথে যোগ করুন)
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MultiAccountChatApp() {
    val context = LocalContext.current
    // ... (আপনার আগের কোড)

    // --- অটো-আপডেট লজিক ---
    val scope = rememberCoroutineScope()
    var updateState by remember { mutableStateOf<UpdateDialogState>(UpdateDialogState.Hidden) }
    val updater = remember { GitHubReleaseUpdater(owner = "mdtamimapps", repo = "mulTi") }

    // অ্যাপ চালু হলে একবার আপডেট চেক করুন
    LaunchedEffect(Unit) {
        val currentVersion = getAppVersion(context)
        updater.checkForUpdate(currentVersion).onSuccess { info ->
            if (info.hasUpdate && info.downloadUrl.isNotBlank()) {
                updateState = UpdateDialogState.Available(info)
            }
        }
    }

    // আপডেট ডায়ালগ দেখানো
    when (val state = updateState) {
        is UpdateDialogState.Available -> {
            UpdateAvailableDialog(
                currentVersion = getAppVersion(context),
                update = state.update,
                onDismiss = { updateState = UpdateDialogState.Hidden },
                onDownload = {
                    scope.launch {
                        val info = state.update
                        // ডাউনলোড শুরু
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
                        ).onFailure {
                            // ইনস্টল ব্যর্থ হলে ব্যবহারকারীকে জানান
                        }
                        updateState = UpdateDialogState.Hidden
                    }
                }
            )
        }
        else -> { /* কিছুই করবেন না */ }
    }
    // --- অটো-আপডেট লজিক শেষ ---

    // ... (আপনার আগের UI কোড)
}

// অ্যাপের বর্তমান ভার্সন বের করার হেল্পার ফাংশন
fun getAppVersion(context: Context): String {
    return try {
        val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        pInfo.versionName ?: "1.0"
    } catch (e: Exception) {
        "1.0"
    }
}
