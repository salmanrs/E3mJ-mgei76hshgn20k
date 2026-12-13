package app.nora.client

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val NoraBackground = Color(0xFFF5F7F1)
private val NoraSurface = Color(0xFFFFFFFF)
private val NoraInk = Color(0xFF17251D)
private val NoraMuted = Color(0xFF718077)
private val NoraLine = Color(0xFFE2E9E1)
private val NoraForest = Color(0xFF173B2A)
private val NoraMint = Color(0xFFA5F1C4)
private val NoraSoft = Color(0xFFE8F4EB)

class MainActivity : ComponentActivity() {
    private lateinit var qrLauncher: ActivityResultLauncher<ScanOptions>
    private lateinit var vpnPermissionLauncher: ActivityResultLauncher<Intent>
    private var pendingProfile: ServerProfile? = null
    private var scannedLinkHandler: ((String) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        qrLauncher = registerForActivityResult(ScanContract()) { result ->
            result.contents?.takeIf { it.isNotBlank() }?.let { scannedLinkHandler?.invoke(it) }
        }
        vpnPermissionLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    pendingProfile?.let(::startVpnService)
                } else {
                    NoraState.update(VpnStatus.DISCONNECTED, message = "اجازهٔ اتصال VPN داده نشد.")
                    Toast.makeText(this, "برای اتصال، اجازهٔ VPN لازم است.", Toast.LENGTH_SHORT).show()
                }
                pendingProfile = null
            }

        setContent {
            val colors = lightColorScheme(
                primary = NoraForest,
                onPrimary = Color.White,
                secondary = Color(0xFF4D8863),
                onSecondary = Color.White,
                background = NoraBackground,
                onBackground = NoraInk,
                surface = NoraSurface,
                onSurface = NoraInk,
                outline = NoraLine
            )
            MaterialTheme(colorScheme = colors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val context = this@MainActivity
                    var profiles by remember { mutableStateOf(ProfileStore.load(context)) }
                    var selectedId by remember {
                        mutableStateOf(
                            ProfileStore.selectedId(context)
                                ?: profiles.firstOrNull()?.id
                        )
                    }
                    val status by NoraState.status.collectAsState()
                    val activeProfile by NoraState.activeProfile.collectAsState()
                    val statusMessage by NoraState.message.collectAsState()
                    val snackbarHost = remember { SnackbarHostState() }
                    val scope = rememberCoroutineScope()

                    val importHandler: (String) -> Unit = { raw ->
                        scope.launch {
                            try {
                                val imported = withContext(Dispatchers.IO) {
                                    ProfileImporter.parse(raw)
                                }
                                profiles = ProfileStore.append(context, profiles, imported)
                                selectedId = imported.firstOrNull()?.id ?: selectedId
                                selectedId?.let { ProfileStore.select(context, it) }
                                snackbarHost.showSnackbar(
                                    if (imported.size == 1) "سرور اضافه شد."
                                    else imported.size.toString() + " سرور اضافه شد."
                                )
                            } catch (error: Exception) {
                                snackbarHost.showSnackbar(
                                    error.message?.take(160) ?: "واردکردن کانفیگ انجام نشد."
                                )
                            }
                        }
                    }
                    scannedLinkHandler = importHandler

                    NoraApp(
                        profiles = profiles,
                        selectedId = selectedId,
                        status = status,
                        activeProfile = activeProfile,
                        statusMessage = statusMessage,
                        snackbarHost = snackbarHost,
                        onSelectProfile = { profile ->
                            selectedId = profile.id
                            ProfileStore.select(context, profile.id)
                        },
                        onRemoveProfile = { profile ->
                            profiles = ProfileStore.remove(context, profiles, profile.id)
                            selectedId = ProfileStore.selectedId(context)
                            scope.launch { snackbarHost.showSnackbar("پروفایل حذف شد.") }
                        },
                        onImport = importHandler,
                        onScan = {
                            val options = ScanOptions()
                                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                .setPrompt("کد QR سرور را روبه‌روی دوربین بگیر")
                                .setBeepEnabled(false)
                                .setOrientationLocked(false)
                            qrLauncher.launch(options)
                        },
                        onConnect = {
                            val profile = profiles.firstOrNull { it.id == selectedId }
                            if (profile == null) {
                                scope.launch { snackbarHost.showSnackbar("اول یک سرور اضافه کن.") }
                            } else {
                                requestVpnPermission(profile)
                            }
                        },
                        onDisconnect = { stopVpnService() },
                        onMessage = { message ->
                            scope.launch { snackbarHost.showSnackbar(message) }
                        }
                    )
                }
            }
        }
    }

    private fun requestVpnPermission(profile: ServerProfile) {
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent == null) {
            startVpnService(profile)
        } else {
            pendingProfile = profile
            vpnPermissionLauncher.launch(prepareIntent)
        }
    }

    private fun startVpnService(profile: ServerProfile) {
        val intent = Intent(this, NoraVpnService::class.java)
            .putExtra(NoraVpnService.EXTRA_OUTBOUND_JSON, profile.outboundJson)
            .putExtra(NoraVpnService.EXTRA_PROFILE_NAME, profile.name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopVpnService() {
        val intent = Intent(this, NoraVpnService::class.java).setAction(NoraVpnService.ACTION_STOP)
        startService(intent)
    }
}

@Composable
private fun NoraApp(
    profiles: List<ServerProfile>,
    selectedId: String?,
    status: VpnStatus,
    activeProfile: String?,
    statusMessage: String?,
    snackbarHost: SnackbarHostState,
    onSelectProfile: (ServerProfile) -> Unit,
    onRemoveProfile: (ServerProfile) -> Unit,
    onImport: (String) -> Unit,
    onScan: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onMessage: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    var showImportDialog by remember { mutableStateOf(false) }
    var inputValue by remember { mutableStateOf("") }
    val selectedProfile = profiles.firstOrNull { it.id == selectedId }

    Scaffold(
        containerColor = NoraBackground,
        contentWindowInsets = WindowInsets.navigationBars,
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            NavigationBar(containerColor = NoraSurface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Text("⌂", fontSize = 21.sp) },
                    label = { Text("خانه") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Text("⇄", fontSize = 19.sp) },
                    label = { Text("سرورها") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Text("⋯", fontSize = 20.sp) },
                    label = { Text("تنظیمات") }
                )
            }
        }
    ) { padding ->
        when (selectedTab) {
            0 -> HomeScreen(
                modifier = Modifier.padding(padding),
                profiles = profiles,
                selectedProfile = selectedProfile,
                status = status,
                activeProfile = activeProfile,
                statusMessage = statusMessage,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onOpenServers = { selectedTab = 1 },
                onOpenImport = {
                    inputValue = ""
                    showImportDialog = true
                },
                onScan = onScan
            )
            1 -> ServersScreen(
                modifier = Modifier.padding(padding),
                profiles = profiles,
                selectedId = selectedId,
                onSelect = onSelectProfile,
                onRemove = onRemoveProfile,
                onOpenImport = {
                    inputValue = ""
                    showImportDialog = true
                },
                onScan = onScan
            )
            else -> SettingsScreen(Modifier.padding(padding))
        }
    }

    if (showImportDialog) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("افزودن سرور", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "لینک تکی، نشانی اشتراک HTTPS یا JSON کانفیگ Xray را وارد کن.",
                        color = NoraMuted,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = inputValue,
                        onValueChange = { inputValue = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 6,
                        placeholder = { Text("لینک یا JSON کانفیگ") },
                        shape = RoundedCornerShape(15.dp)
                    )
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val pasted = clipboard.primaryClip
                                ?.getItemAt(0)
                                ?.coerceToText(context)
                                ?.toString()
                                .orEmpty()
                            if (pasted.isBlank()) onMessage("متنی در حافظهٔ موقت نیست.")
                            else inputValue = pasted
                        }
                    ) {
                        Text("چسباندن از حافظه")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (inputValue.isBlank()) {
                            onMessage("لینک یا کانفیگ را وارد کن.")
                        } else {
                            onImport(inputValue)
                            inputValue = ""
                            showImportDialog = false
                        }
                    }
                ) { Text("افزودن") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("انصراف") }
            },
            containerColor = NoraSurface,
            shape = RoundedCornerShape(24.dp)
        )
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier,
    profiles: List<ServerProfile>,
    selectedProfile: ServerProfile?,
    status: VpnStatus,
    activeProfile: String?,
    statusMessage: String?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenImport: () -> Unit,
    onScan: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item { BrandHeader() }
        item {
            ConnectionCard(
                status = status,
                profileName = activeProfile ?: selectedProfile?.name,
                statusMessage = statusMessage,
                onConnect = onConnect,
                onDisconnect = onDisconnect
            )
        }
        item {
            SectionHeading(
                title = "ورود سریع",
                subtitle = "سرور را با لینک، اشتراک یا QR اضافه کن."
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenImport,
                    modifier = Modifier.weight(1f).height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NoraForest)
                ) {
                    Text("افزودن لینک", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onScan,
                    modifier = Modifier.weight(1f).height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, NoraLine)
                ) {
                    Text("اسکن QR", color = NoraInk, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("سرورهای من", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = NoraInk)
                    Text(
                        profiles.size.toString() + " پروفایل ذخیره‌شده",
                        fontSize = 12.sp,
                        color = NoraMuted
                    )
                }
                TextButton(onClick = onOpenServers) { Text("همهٔ سرورها") }
            }
        }
        if (profiles.isEmpty()) {
            item { EmptyProfilesCard() }
        } else {
            items(profiles.take(3), key = { it.id }) { profile ->
                CompactProfileCard(
                    profile = profile,
                    selected = profile.id == selectedProfile?.id,
                    onClick = onOpenServers
                )
            }
        }
        item { PrivacyNote() }
    }
}

@Composable
private fun BrandHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(NoraForest),
            contentAlignment = Alignment.Center
        ) {
            Text("ن", color = NoraMint, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("نورا", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk)
            Text("X R A Y   C L I E N T", fontSize = 9.sp, color = NoraMuted, letterSpacing = 1.5.sp)
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(NoraSoft)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text("نسخهٔ اولیه", fontSize = 11.sp, color = NoraForest, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ConnectionCard(
    status: VpnStatus,
    profileName: String?,
    statusMessage: String?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    val isConnected = status == VpnStatus.CONNECTED
    val isConnecting = status == VpnStatus.CONNECTING
    val title = when (status) {
        VpnStatus.CONNECTED -> "متصل"
        VpnStatus.CONNECTING -> "در حال اتصال"
        VpnStatus.ERROR -> "اتصال انجام نشد"
        VpnStatus.DISCONNECTED -> "آمادهٔ اتصال"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = NoraForest)
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("وضعیت اتصال", fontSize = 12.sp, color = Color(0xFFC9D8CE))
                    Spacer(Modifier.height(5.dp))
                    Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        profileName ?: "هنوز سروری انتخاب نشده",
                        fontSize = 13.sp,
                        color = Color(0xFFD8E5DC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        color = NoraMint,
                        strokeWidth = 3.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) NoraMint else Color(0xFF91A69A))
                    )
                }
            }
            if (!statusMessage.isNullOrBlank() && status == VpnStatus.ERROR) {
                Spacer(Modifier.height(10.dp))
                Text(statusMessage, fontSize = 12.sp, color = Color(0xFFFFD3C9))
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = if (isConnected) onDisconnect else onConnect,
                enabled = !isConnecting,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NoraMint,
                    contentColor = NoraForest,
                    disabledContainerColor = Color(0xFF52725E),
                    disabledContentColor = Color.White
                )
            ) {
                Text(
                    if (isConnected) "قطع اتصال" else if (isConnecting) "در حال اتصال…" else "اتصال",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column {
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = NoraInk)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, fontSize = 12.sp, color = NoraMuted)
    }
}

@Composable
private fun EmptyProfilesCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NoraSurface),
        border = BorderStroke(1.dp, NoraLine),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("◇", fontSize = 30.sp, color = Color(0xFF4D8863))
            Spacer(Modifier.height(8.dp))
            Text("هنوز سروری اضافه نکرده‌ای", fontWeight = FontWeight.Bold, color = NoraInk)
            Text(
                "با لینک یا QR، اولین پروفایل را وارد کن.",
                fontSize = 12.sp,
                color = NoraMuted
            )
        }
    }
}

@Composable
private fun CompactProfileCard(
    profile: ServerProfile,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (selected) NoraSoft else NoraSurface),
        border = BorderStroke(1.dp, if (selected) Color(0xFFB7D9C0) else NoraLine),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Text("⇄", color = NoraForest, fontSize = 19.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.name, color = NoraInk, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("پروفایل Xray", color = NoraMuted, fontSize = 11.sp)
            }
            if (selected) {
                Text("انتخاب‌شده", color = NoraForest, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ServersScreen(
    modifier: Modifier,
    profiles: List<ServerProfile>,
    selectedId: String?,
    onSelect: (ServerProfile) -> Unit,
    onRemove: (ServerProfile) -> Unit,
    onOpenImport: () -> Unit,
    onScan: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { BrandHeader() }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("سرورها", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk)
                    Text("پروفایل‌ها روی همین دستگاه نگهداری می‌شوند.", color = NoraMuted, fontSize = 12.sp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenImport,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(15.dp)
                ) { Text("افزودن لینک", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = onScan,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(15.dp)
                ) { Text("اسکن QR", color = NoraInk, fontWeight = FontWeight.Bold) }
            }
        }
        if (profiles.isEmpty()) {
            item { EmptyProfilesCard() }
        } else {
            items(profiles, key = { it.id }) { profile ->
                ProfileRow(
                    profile = profile,
                    selected = profile.id == selectedId,
                    onClick = { onSelect(profile) },
                    onRemove = { onRemove(profile) }
                )
            }
        }
    }
}

@Composable
private fun ProfileRow(
    profile: ServerProfile,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (selected) NoraSoft else NoraSurface),
        border = BorderStroke(1.dp, if (selected) Color(0xFFB7D9C0) else NoraLine),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, end = 10.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.name, color = NoraInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(if (selected) "سرور انتخاب‌شده" else "برای انتخاب لمس کن", color = NoraMuted, fontSize = 11.sp)
            }
            TextButton(onClick = onRemove) {
                Text("حذف", color = Color(0xFF9B4339), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { BrandHeader() }
        item {
            Text("تنظیمات", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk)
        }
        item {
            SettingsCard(
                title = "حریم خصوصی",
                body = "پروفایل‌ها به‌صورت رمزگذاری‌شده روی دستگاه ذخیره می‌شوند. حساب کاربری یا ابزار تحلیل آماری در این نسخه وجود ندارد."
            )
        }
        item {
            SettingsCard(
                title = "دربارهٔ نورا",
                body = "نورا یک کلاینت است و سرور یا اشتراک اینترنتی ارائه نمی‌کند. برای اتصال، کانفیگ سرور خودت را وارد کن."
            )
        }
        item {
            SettingsCard(
                title = "نسخه",
                body = "نورا 0.1.0 · رابط فارسی · هستهٔ Xray"
            )
        }
        item { PrivacyNote() }
    }
}

@Composable
private fun SettingsCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NoraSurface),
        border = BorderStroke(1.dp, NoraLine),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = NoraInk)
            Spacer(Modifier.height(6.dp))
            Text(body, fontSize = 12.sp, color = NoraMuted, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun PrivacyNote() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFEBEFE9))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("●", color = Color(0xFF43825A), fontSize = 13.sp)
        Spacer(Modifier.width(9.dp))
        Text(
            "نورا سرور VPN ارائه نمی‌کند؛ اتصال با کانفیگی انجام می‌شود که خودت وارد می‌کنی.",
            color = Color(0xFF516057),
            fontSize = 11.sp,
            lineHeight = 17.sp
        )
    }
}
