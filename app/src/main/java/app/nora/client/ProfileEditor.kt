package app.nora.client

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun profileLabel(fa: String, en: String) = if (NoraPreferences.language == "en") en else fa

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileParameterEditor(
    profile: ServerProfile,
    onSave: (ServerProfile, ServerProfile) -> Unit,
    onDelete: (() -> Unit)? = null,
    onAdvanced: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val form = remember(profile) { ConfigForm(profile) }
    val values = remember(profile) { mutableStateMapOf<ConfigField, String>() }
    var invalid by remember(profile) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val network = values[form.network] ?: form.initial(form.network)
    val security = values[form.security] ?: form.initial(form.security)
    val fields = remember(form, network, security) { form.fields(network, security) }
    Dialog(onDismissRequest = { if (!saving) onDismiss() }, properties = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false
    )) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                TopAppBar(
                    title = { Text(form.protocol.uppercase()) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    navigationIcon = {
                        IconButton(onClick = onDismiss, enabled = !saving) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, profileLabel("بازگشت", "Back"))
                        }
                    },
                    actions = {
                        if (onDelete != null) IconButton(onClick = { confirmDelete = true }, enabled = !saving) {
                            Icon(Icons.Filled.DeleteOutline, profileLabel("حذف کانفیگ", "Delete profile"))
                        }
                        IconButton(enabled = !saving, onClick = {
                            val draft = values.toMap()
                            saving = true
                            scope.launch {
                                try {
                                    val edited = withContext(Dispatchers.Default) { form.save(draft) }
                                    onSave(profile, edited)
                                    onDismiss()
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (_: Exception) {
                                    invalid = true
                                } finally {
                                    saving = false
                                }
                            }
                        }) {
                            Icon(Icons.Filled.Check, profileLabel("ذخیره", "Save"), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                )
                if (invalid) {
                    Text(
                        profileLabel("نام، آدرس، پورت و مقادیر فرم را بررسی کن.", "Check the name, address, port, and field values."),
                        Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    fields.forEach { field ->
                        key(field) {
                            val value = values[field] ?: form.initial(field)
                            ConfigInput(field, value, field == form.name, !saving) {
                                values[field] = it
                                invalid = false
                            }
                        }
                    }
                    if (profile.subscriptionId != null) {
                        Text(
                            profileLabel("به‌روزرسانی اشتراک ممکن است ویرایش محلی را جایگزین کند.",
                                "Refreshing the subscription may replace local edits."),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (onAdvanced != null) OutlinedButton(enabled = !saving, onClick = onAdvanced, modifier = Modifier.fillMaxWidth()) {
                        Text(profileLabel("ویرایش پیشرفتهٔ لینک، JSON یا YAML", "Advanced link, JSON or YAML editor"))
                    }
                }
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(profileLabel("حذف کانفیگ", "Delete profile")) },
            text = { Text(profile.name) },
            confirmButton = { TextButton(onClick = { onDelete(); onDismiss() }) { Text(profileLabel("حذف", "Delete")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(profileLabel("انصراف", "Cancel")) } }
        )
    }
}

@Composable
private fun ConfigInput(
    field: ConfigField,
    value: String,
    isName: Boolean,
    enabled: Boolean,
    onValue: (String) -> Unit
) {
    val direction = if (isName) LocalLayoutDirection.current else LayoutDirection.Ltr
    val numeric = field.kind == ConfigField.Kind.PORT || field.kind == ConfigField.Kind.INTEGER
    var expanded by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Box(Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value,
                onValueChange = onValue,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                singleLine = field.path.last() != "encryption",
                maxLines = 4,
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
                label = { Text(profileLabel(field.fa, field.en)) },
                trailingIcon = if (field.options.isEmpty()) null else {
                    {
                        IconButton(onClick = { expanded = true }, enabled = enabled) {
                            Icon(Icons.Filled.KeyboardArrowDown, profileLabel("انتخاب مقدار", "Choose value"))
                        }
                    }
                }
            )
            if (field.options.isNotEmpty()) {
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    (field.options + value).distinct().forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.ifEmpty { profileLabel("خالی", "Empty") }) },
                            trailingIcon = if (option == value) {{ Icon(Icons.Filled.Check, null) }} else null,
                            onClick = { onValue(option); expanded = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileShareDialog(profile: ServerProfile, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var payload by remember(profile) { mutableStateOf<Result<String>?>(null) }
    var showQr by remember { mutableStateOf(false) }
    var qr by remember(profile) { mutableStateOf<Result<ImageBitmap>?>(null) }
    LaunchedEffect(profile) {
        payload = withContext(Dispatchers.Default) { runCatching { ProfileImporter.singleConfig(profile) } }
    }
    val content = payload?.getOrNull()
    LaunchedEffect(showQr, content) {
        if (showQr && content != null && qr == null) {
            qr = withContext(Dispatchers.Default) { runCatching { qrBitmap(content) } }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (showQr) profileLabel("کد QR کانفیگ", "Config QR code")
            else profileLabel("اشتراک‌گذاری کانفیگ", "Share profile")) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    payload == null -> CircularProgressIndicator(Modifier.size(26.dp))
                    content == null -> Text(profileLabel("کانفیگ قابل اشتراک‌گذاری نیست.", "Unable to share this profile."))
                    showQr -> {
                        val bitmap = qr?.getOrNull()
                        when {
                            bitmap != null -> Image(bitmap, profileLabel("کد QR کانفیگ", "Config QR code"),
                                Modifier.fillMaxWidth().widthIn(max = 320.dp).aspectRatio(1f).background(Color.White))
                            qr == null -> CircularProgressIndicator(Modifier.size(26.dp))
                            else -> Text(profileLabel("ساخت کد QR ممکن نشد. می‌توانی کانفیگ را کپی کنی.",
                                "Could not generate a QR code. You can still copy the profile."))
                        }
                    }
                }
                if (content != null) {
                    val copyLabel = profileLabel("کپی در کلیپ‌بورد", "Copy to clipboard")
                    val copied = profileLabel("کانفیگ کپی شد.", "Profile copied.")
                    ListItem(
                        headlineContent = { Text(copyLabel) },
                        leadingContent = { Icon(Icons.Filled.ContentCopy, null) },
                        modifier = Modifier.profileAction(copyLabel) {
                            val clip = ClipData.newPlainText("Nora VPN", content)
                            val sensitiveKey = if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE
                                else "android.content.extra.IS_SENSITIVE"
                            clip.description.extras = PersistableBundle().apply { putBoolean(sensitiveKey, true) }
                            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                            if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                            if (!showQr) onDismiss()
                        }
                    )
                    if (!showQr) {
                        val qrLabel = profileLabel("نمایش کد QR", "Show QR code")
                        ListItem(headlineContent = { Text(qrLabel) }, leadingContent = { Icon(Icons.Filled.QrCode, null) },
                            modifier = Modifier.profileAction(qrLabel) { showQr = true })
                        val other = profileLabel("برنامه‌های دیگر", "Other apps")
                        ListItem(headlineContent = { Text(other) }, leadingContent = { Icon(Icons.Filled.Share, null) },
                            modifier = Modifier.profileAction(other) {
                                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, content)
                                context.startActivity(Intent.createChooser(intent, other))
                                onDismiss()
                            })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(profileLabel("بستن", "Close")) } }
    )
}

private fun Modifier.profileAction(label: String, action: () -> Unit) =
    clickable(onClickLabel = label, role = Role.Button, onClick = action)

internal fun encodeProfileQr(content: String, size: Int = 768) = QRCodeWriter().encode(
    content, BarcodeFormat.QR_CODE, size, size,
    mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 4)
)

private fun qrBitmap(content: String): ImageBitmap {
    val matrix = encodeProfileQr(content)
    val pixels = IntArray(matrix.width * matrix.height) { index ->
        if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return android.graphics.Bitmap.createBitmap(pixels, matrix.width, matrix.height,
        android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

internal data class PendingCoreImport(
    val core: ProfileCore,
    val profiles: List<ServerProfile>,
    val sources: List<SubscriptionSource>,
    val total: Int
)

@Composable
internal fun CoreImportDialog(
    choices: List<PendingCoreImport>,
    onChoose: (PendingCoreImport) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember(choices) { mutableStateOf<PendingCoreImport?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(profileLabel("انتخاب هستهٔ کانفیگ", "Choose a profile core")) },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(choices, key = { it.core.id }) { choice ->
                    val count = choice.profiles.size
                    val label = choice.core.label
                    ListItem(
                        headlineContent = { Text(label) },
                        supportingContent = {
                            Text(profileLabel("سازگار با $count از " + choice.total + " کانفیگ",
                                "$count of " + choice.total + " profiles compatible"))
                        },
                        leadingContent = { RadioButton(selected == choice, onClick = null) },
                        modifier = Modifier.profileAction(label) { selected = choice }
                    )
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(profileLabel("انصراف", "Cancel")) } },
        confirmButton = {
            TextButton(onClick = { selected?.let(onChoose) }, enabled = selected != null) {
                Text(profileLabel("وارد کردن", "Import"))
            }
        }
    )
}

@Composable
internal fun ManualCoreDialog(onChoose: (ServerProfile) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val available = remember(context) { ProfileCore.entries.filter { CoreProcess.available(context, it) } }
    var core by remember { mutableStateOf(ProfileCore.XRAY) }
    var protocol by remember { mutableStateOf(ProfileFormats.manualProtocols(core).first()) }
    var coreMenu by remember { mutableStateOf(false) }
    var protocolMenu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(profileLabel("افزودن دستی سرور", "Add a server manually")) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(profileLabel("هسته", "Core"))
                Box {
                    OutlinedButton(onClick = { coreMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(core.label) }
                    DropdownMenu(coreMenu, onDismissRequest = { coreMenu = false }) {
                        available.forEach { choice ->
                            DropdownMenuItem(text = { Text(choice.label) }, onClick = {
                                core = choice
                                protocol = ProfileFormats.manualProtocols(choice).first()
                                coreMenu = false
                            })
                        }
                    }
                }
                Text(profileLabel("پروتکل", "Protocol"))
                Box {
                    OutlinedButton(onClick = { protocolMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(protocol) }
                    DropdownMenu(protocolMenu, onDismissRequest = { protocolMenu = false }) {
                        ProfileFormats.manualProtocols(core).forEach { choice ->
                            DropdownMenuItem(text = { Text(choice) }, onClick = { protocol = choice; protocolMenu = false })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onChoose(ProfileFormats.draft(core, protocol)) }) {
            Text(profileLabel("ادامه", "Continue"))
        } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(profileLabel("انصراف", "Cancel")) } }
    )
}
