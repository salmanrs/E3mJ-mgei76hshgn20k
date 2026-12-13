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
import androidx.compose.foundation.border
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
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

private val NoraBackground = Color(0xFF0D1117)
private val NoraSurface = Color(0xFF151B23)
private val NoraSurfaceRaised = Color(0xFF1D2530)
private val NoraInk = Color(0xFFF3F5F7)
private val NoraMuted = Color(0xFF9AA7B6)
private val NoraLine = Color(0xFF303A47)
private val NoraAccent = Color(0xFFFF7A1A)
private val NoraAccentSoft = Color(0xFF35261E)
private val NoraGreen = Color(0xFF59C58A)
private val NoraRed = Color(0xFFFF756E)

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
            val colors = darkColorScheme(
                primary = NoraAccent,
                onPrimary = Color.White,
                secondary = NoraGreen,
                onSecondary = Color(0xFF0D1117),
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
    val activityEvents = remember { mutableStateListOf<String>() }

    LaunchedEffect(status, activeProfile, statusMessage) {
        val stateText = when (status) {
            VpnStatus.CONNECTED -> "اتصال برقرار شد"
            VpnStatus.CONNECTING -> "درخواست اتصال شروع شد"
            VpnStatus.ERROR -> "خطا در اتصال"
            VpnStatus.DISCONNECTED -> "اتصال قطع شد"
        }
        val profileText = activeProfile?.let { " · " + it }.orEmpty()
        val messageText = if (status == VpnStatus.ERROR && !statusMessage.isNullOrBlank()) {
            " — " + statusMessage
        } else ""
        val event = stateText + profileText + messageText
        if (activityEvents.firstOrNull() != event) {
            activityEvents.add(0, event)
            while (activityEvents.size > 40) activityEvents.removeAt(activityEvents.lastIndex)
        }
    }

    Scaffold(
        containerColor = NoraBackground,
        contentWindowInsets = WindowInsets.navigationBars,
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            val tabs = listOf(
                "⌂" to "خانه",
                "⌖" to "سرورها",
                "◎" to "حساب",
                "⚙" to "تنظیمات",
                "◷" to "گزارش"
            )
            NavigationBar(containerColor = NoraSurface, contentColor = NoraInk) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            Text(tab.first, fontSize = 19.sp, color = if (selectedTab == index) NoraAccent else NoraMuted)
                        },
                        label = { Text(tab.second, fontSize = 9.sp, maxLines = 1) }
                    )
                }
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
            2 -> AccountScreen(
                modifier = Modifier.padding(padding),
                profiles = profiles,
                selectedProfile = selectedProfile,
                onOpenServers = { selectedTab = 1 }
            )
            3 -> SettingsScreen(Modifier.padding(padding))
            else -> ActivityScreen(
                modifier = Modifier.padding(padding),
                events = activityEvents,
                onClear = { activityEvents.clear() }
            )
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
            SectionHeading(
                title = "کنترل اتصال",
                subtitle = "وضعیت تونل Xray را از اینجا مدیریت کن."
            )
        }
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
            SelectedServerCard(profile = selectedProfile, onClick = onOpenServers)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenImport,
                    modifier = Modifier.weight(1f).height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NoraAccent)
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
        item { ConnectionDetailsCard(status, profiles.size, selectedProfile) }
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
                .background(NoraAccent),
            contentAlignment = Alignment.Center
        ) {
            Text("ن", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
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
                .background(NoraSurfaceRaised)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text("نسخهٔ ۰٫۱", fontSize = 10.sp, color = NoraMuted, fontWeight = FontWeight.Bold)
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
        VpnStatus.CONNECTED -> "اتصال برقرار است"
        VpnStatus.CONNECTING -> "در حال اتصال"
        VpnStatus.ERROR -> "اتصال انجام نشد"
        VpnStatus.DISCONNECTED -> "آمادهٔ اتصال"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = NoraSurface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("وضعیت اتصال", fontSize = 12.sp, color = NoraMuted)
            Spacer(Modifier.height(6.dp))
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = NoraInk)
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .border(1.dp, (if (isConnected) NoraGreen else NoraAccent).copy(alpha = 0.65f), CircleShape)
                    .padding(9.dp)
                    .border(1.dp, NoraLine, CircleShape)
                    .padding(9.dp)
                    .clip(CircleShape)
                    .background(if (isConnected) Color(0xFF1D3028) else NoraAccentSoft)
                    .clickable(enabled = !isConnecting) {
                        if (isConnected) onDisconnect() else onConnect()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(color = NoraAccent, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("⏻", color = if (isConnected) NoraGreen else NoraAccent, fontSize = 38.sp)
                        Text(if (isConnected) "قطع اتصال" else "اتصال", color = NoraInk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                profileName ?: "یک سرور انتخاب کن",
                fontSize = 12.sp,
                color = NoraMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!statusMessage.isNullOrBlank() && status == VpnStatus.ERROR) {
                Spacer(Modifier.height(10.dp))
                Text(statusMessage, fontSize = 12.sp, color = NoraRed)
            }
        }
    }
}

@Composable
private fun SelectedServerCard(profile: ServerProfile?, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NoraSurfaceRaised)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(NoraAccentSoft),
                contentAlignment = Alignment.Center
            ) { Text("⌖", color = NoraAccent, fontSize = 23.sp) }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("موقعیت انتخاب‌شده", color = NoraMuted, fontSize = 11.sp)
                Text(profile?.name ?: "انتخاب سرور", color = NoraInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (profile == null) "از کانفیگ‌های خودت انتخاب کن" else "پروفایل Xray واردشده", color = NoraMuted, fontSize = 10.sp)
            }
            Text("‹", color = NoraMuted, fontSize = 25.sp)
        }
    }
}

@Composable
private fun ConnectionDetailsCard(status: VpnStatus, profileCount: Int, profile: ServerProfile?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NoraSurface)
    ) {
        Column(modifier = Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text("جزئیات اتصال", color = NoraInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            DetailRow("وضعیت تونل", when (status) {
                VpnStatus.CONNECTED -> "فعال"
                VpnStatus.CONNECTING -> "در حال اتصال"
                VpnStatus.ERROR -> "خطا"
                VpnStatus.DISCONNECTED -> "قطع"
            })
            DetailRow("سرور", profile?.name ?: "انتخاب نشده")
            DetailRow("پروفایل‌های ذخیره‌شده", profileCount.toString())
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = NoraMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, color = NoraInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Text("◇", fontSize = 30.sp, color = NoraAccent)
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
        colors = CardDefaults.cardColors(containerColor = if (selected) NoraAccentSoft else NoraSurface),
        border = BorderStroke(1.dp, if (selected) NoraAccent.copy(alpha = 0.6f) else NoraLine),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(NoraSurfaceRaised),
                contentAlignment = Alignment.Center
            ) {
                Text("⌖", color = NoraAccent, fontSize = 19.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.name, color = NoraInk, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("پروفایل Xray", color = NoraMuted, fontSize = 11.sp)
            }
            if (selected) {
                Text("انتخاب‌شده", color = NoraAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NoraAccent)
                ) { Text("افزودن لینک", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = onScan,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(15.dp),
                    border = BorderStroke(1.dp, NoraLine)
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
        colors = CardDefaults.cardColors(containerColor = if (selected) NoraAccentSoft else NoraSurface),
        border = BorderStroke(1.dp, if (selected) NoraAccent.copy(alpha = 0.6f) else NoraLine),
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
                Text("حذف", color = NoraRed, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AccountScreen(
    modifier: Modifier,
    profiles: List<ServerProfile>,
    selectedProfile: ServerProfile?,
    onOpenServers: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { BrandHeader() }
        item {
            Column {
                Text("حساب من", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk)
                Text("وضعیت حساب و پروفایل‌های این دستگاه", fontSize = 12.sp, color = NoraMuted)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NoraSurface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(NoraAccentSoft),
                            contentAlignment = Alignment.Center
                        ) { Text("N", color = NoraAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(11.dp))
                        Column {
                            Text("حساب سرویس نورا", color = NoraInk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("ورود حسابی تنظیم نشده", color = NoraMuted, fontSize = 11.sp)
                        }
                    }
                    Text(
                        "نمایش سهمیه و انتخاب لوکیشن‌های سرویس به API حساب نورا نیاز دارد. فعلاً می‌توانی کانفیگ‌های Xray خودت را وارد کنی.",
                        color = NoraMuted,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NoraSurfaceRaised),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    Text("پروفایل‌های این دستگاه", color = NoraInk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    DetailRow("تعداد ذخیره‌شده", profiles.size.toString())
                    DetailRow("پروفایل انتخاب‌شده", selectedProfile?.name ?: "انتخاب نشده")
                    Text("کانفیگ‌ها روی همین دستگاه نگهداری می‌شوند.", color = NoraMuted, fontSize = 11.sp)
                }
            }
        }
        item {
            Button(
                onClick = onOpenServers,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NoraAccent)
            ) { Text("مدیریت سرورها", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ActivityScreen(modifier: Modifier, events: List<String>, onClear: () -> Unit) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        item { BrandHeader() }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("گزارش فعالیت", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk)
                    Text("رویدادهای وضعیت اتصال در این اجرا", fontSize = 12.sp, color = NoraMuted)
                }
                if (events.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("پاک‌کردن", color = NoraMuted, fontSize = 11.sp) }
                }
            }
        }
        if (events.isEmpty()) {
            item { SettingsCard("گزارشی نیست", "پس از تغییر وضعیت اتصال، رویدادها اینجا نمایش داده می‌شوند.") }
        } else {
            items(events) { event ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = NoraSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(8.dp).clip(CircleShape).background(
                                when {
                                    event.startsWith("اتصال برقرار شد") -> NoraGreen
                                    event.startsWith("خطا") -> NoraRed
                                    else -> NoraAccent
                                }
                            )
                        )
                        Spacer(Modifier.width(11.dp))
                        Text(event, color = NoraInk, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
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
                title = "اتصال",
                body = "تونل از سرویس VPN اندروید و هستهٔ Xray اجرا می‌شود. موقعیت و تأخیر فقط از دادهٔ کانفیگ قابل تشخیص است."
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
                body = "نورا ۰٫۱ · رابط فارسی · هستهٔ Xray"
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
            .background(NoraSurfaceRaised)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("●", color = NoraGreen, fontSize = 13.sp)
        Spacer(Modifier.width(9.dp))
        Text(
            "نورا سرور VPN ارائه نمی‌کند؛ اتصال با کانفیگی انجام می‌شود که خودت وارد می‌کنی.",
            color = NoraMuted,
            fontSize = 11.sp,
            lineHeight = 17.sp
        )
    }
}
