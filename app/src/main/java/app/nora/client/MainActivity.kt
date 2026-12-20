package app.nora.client

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.core.view.WindowCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.util.Locale

private val NoraBackground: Color
    get() = if (NoraPreferences.darkTheme) Color(0xFF101216) else Color(0xFFF4F6F8)
private val NoraSurface: Color
    get() = if (NoraPreferences.darkTheme) Color(0xFF1B1E24) else Color.White
private val NoraSurfaceRaised: Color
    get() = if (NoraPreferences.darkTheme) Color(0xFF252A32) else Color(0xFFF2F4F7)
private val NoraInk: Color
    get() = if (NoraPreferences.darkTheme) Color(0xFFF2F3F5) else Color(0xFF20232B)
private val NoraMuted: Color
    get() = if (NoraPreferences.darkTheme) Color(0xFFA8AFBA) else Color(0xFF717783)
private val NoraLine: Color
    get() = if (NoraPreferences.darkTheme) Color(0xFF3A414C) else Color(0xFFE1E4E9)
private data class NoraAccentOption(val key: String, val label: String, val color: Color)
private val NoraAccentOptions = listOf(
    NoraAccentOption("orange", "نارنجی", Color(0xFFCA5C22)),
    NoraAccentOption("gold", "طلایی", Color(0xFFD9A51F)),
    NoraAccentOption("blue", "آبی", Color(0xFF287DE0)),
    NoraAccentOption("teal", "سبزآبی", Color(0xFF159F98)),
    NoraAccentOption("emerald", "زمردی", Color(0xFF25A96A)),
    NoraAccentOption("red", "قرمز", Color(0xFFE54B54)),
    NoraAccentOption("purple", "بنفش", Color(0xFF9661D9)),
    NoraAccentOption("pink", "صورتی", Color(0xFFE34B91)),
    NoraAccentOption("indigo", "نیلی", Color(0xFF5C5DD6)),
    NoraAccentOption("cyan", "فیروزه‌ای", Color(0xFF19AFC0))
)
private val NoraAccent: Color
    get() = NoraAccentOptions.firstOrNull { it.key == NoraPreferences.accent }?.color ?: NoraAccentOptions.first().color
private val NoraAccentSoft: Color
    get() = NoraAccent.copy(alpha = if (NoraPreferences.darkTheme) 0.18f else 0.09f)
private val NoraGreen = Color(0xFF27875B)
private val NoraRed = Color(0xFFD74444)
private const val ALL_SERVERS = "all"
private const val MANUAL_SERVERS = "manual"
private const val FREE_SERVERS = "free"
private val NoraFontFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

private fun tr(text: String): String = if (NoraPreferences.language == "en") {
    when {
        text.startsWith("اشتراک به‌روز شد؛ ") -> "Subscription refreshed; " + text.removePrefix("اشتراک به‌روز شد؛ ").replace(" سرور بررسی شد.", " profiles checked.")
        Regex("^\\d+ کانفیگ رایگان اضافه یا به‌روز شد\\.$").matches(text) ->
            "${text.substringBefore(' ')} free configurations added or updated."
        text.startsWith("اشتراک به‌روز شد؛") -> "Subscription refreshed."
        text.startsWith("خطا در اتصال") -> text.replaceFirst("خطا در اتصال", "Connection error")
        text.startsWith("پروفایل: ") -> "Profile: " + text.removePrefix("پروفایل: ")
        text.startsWith("پینگ واقعی: ") -> "Proxy delay: " + text.removePrefix("پینگ واقعی: ")
        text.startsWith("اتصال برقرار شد") -> text.replaceFirst("اتصال برقرار شد", "Connected")
        text.startsWith("درخواست اتصال شروع شد") -> text.replaceFirst("درخواست اتصال شروع شد", "Connection started")
        text.startsWith("اتصال قطع شد") -> text.replaceFirst("اتصال قطع شد", "Disconnected")
        text.startsWith("خطا در اتصال") -> text.replaceFirst("خطا در اتصال", "Connection error")
        text.startsWith("سنجش واقعی انجام نشد: ") -> "Real latency test failed: " + text.removePrefix("سنجش واقعی انجام نشد: ")
        text.startsWith("انتخاب برنامه‌ها · ") -> "Choose apps · " + text.removePrefix("انتخاب برنامه‌ها · ")
        text.contains(" سرور اضافه شد.") -> text.replace(" سرور اضافه شد.", " locations added.")
        else -> englishText[text] ?: text
    }
} else text

private val englishText = mapOf(
    "لطفاً برای دریافت آپدیت‌های بعدی به کانال تلگرام ما بپیوندید." to "Please join our Telegram channel for future updates.",
    "عضویت در کانال تلگرام" to "Join our Telegram channel",
    "برنامه‌ای برای باز کردن لینک پیدا نشد." to "No app could open this link.",
    "انتخاب‌ها به‌صورت خودکار ذخیره می‌شوند." to "Selections are saved automatically.",
    "تمام" to "Done", "توقف پینگ" to "Stop test", "پینگ سرور" to "Test latency",
    "حذف سرورهای بدون پاسخ" to "Delete unresponsive servers",
    "فقط سرورهای آزمایش‌شدهٔ این فهرست حذف می‌شوند. اگر اینترنت قطع بود، دوباره پینگ بگیر." to "Only failed tests in this list will be removed. If you were offline, test again first.",
    "تعداد سرورها" to "Server count", "عملیات سرور" to "Server actions",
    "اشتراک‌گذاری کانفیگ" to "Share configuration", "ویرایش کانفیگ" to "Edit configuration",
    "نام سرور" to "Server name", "کانفیگ قابل اشتراک‌گذاری نیست." to "Could not share this configuration.",
    "یک لینک تکی یا JSON معتبر وارد کن." to "Enter one valid share link or Xray JSON.",
    "به‌روزرسانی اشتراک ممکن است ویرایش محلی را جایگزین کند." to "Refreshing the subscription may overwrite this local edit.",
    "پاسخ سنجش تأخیر از Xray قابل خواندن نبود." to "Invalid latency response from Xray.",
    "تغییرات ذخیره نشد. دوباره تلاش کن." to "Could not save your changes. Try again.",
    "نورا" to "Nora", "نسخهٔ اولیه" to "Version 0.1", "نسخهٔ ۰٫۱" to "Version 0.1",
    "دریافت‌شده" to "Downloaded", "ارسال‌شده" to "Uploaded", "زمان اتصال" to "Session time",
    "مجموع منتقل‌شده" to "Total transferred", "این نشست" to "This session", "آخرین نشست" to "Last session",
    "زمان همین اتصال" to "Current connection", "دریافت + ارسال" to "Download + upload",
    "حجم و زمان اتصال" to "Connection usage", "برای پینگ واقعی، اتصال نورا را موقتاً قطع کن." to "Disconnect Nora temporarily to run a real latency test.",
    "سنجش واقعی انجام نشد." to "Real latency test failed.",
    "سنجش تأخیر Xray در دسترس نیست." to "Xray latency testing is unavailable.",
    "اتصال خصوصی" to "PRIVATE CONNECTION",
    "خانه" to "Overview", "سرورها" to "Locations", "حساب" to "My account", "تنظیمات" to "Settings", "گزارش" to "Activity log",
    "کنترل اتصال" to "Overview", "وضعیت تونل Xray را از اینجا مدیریت کن." to "Manage your VPN connection, locations, and data at a glance.",
    "وضعیت اتصال" to "Connection status", "متصل" to "Connected", "در حال اتصال" to "Connecting",
    "اتصال انجام نشد" to "Connection failed", "اتصال برقرار است" to "Connected", "آمادهٔ اتصال" to "Ready when you are.",
    "قطع اتصال" to "Disconnect", "اتصال" to "Connect", "یک سرور انتخاب کن" to "Choose a location",
    "ورود سریع" to "Quick setup", "سرور را با لینک، اشتراک یا QR اضافه کن." to "Add a server link, subscription, or QR code.",
    "افزودن لینک" to "Add link", "اسکن QR" to "Scan QR", "موقعیت انتخاب‌شده" to "Selected location",
    "انتخاب سرور" to "Choose a location", "از کانفیگ‌های خودت انتخاب کن" to "Choose one of your imported profiles",
    "پروفایل Xray واردشده" to "Imported Xray profile", "جزئیات اتصال" to "Connection details",
    "وضعیت تونل" to "Tunnel status", "فعال" to "Active", "خطا" to "Error", "قطع" to "Disconnected",
    "سرور" to "Location", "انتخاب نشده" to "Not selected", "پروفایل‌های ذخیره‌شده" to "Saved profiles",
    "هنوز سروری اضافه نکرده‌ای" to "No locations yet", "با لینک یا QR، اولین پروفایل را وارد کن." to "Import your first profile using a link or QR code.",
    "برنامه‌ای پیدا نشد." to "No apps found.",
    "پروفایل Xray" to "Xray profile", "انتخاب‌شده" to "Selected", "سرورهای من" to "My locations",
    "همهٔ سرورها" to "All locations", "پروفایل ذخیره‌شده" to "Saved profiles", "همهٔ سرورها" to "All locations",
    "افزودن سرور" to "Add server", "لینک تکی، نشانی اشتراک HTTPS یا JSON کانفیگ Xray را وارد کن." to "Enter a server link, HTTPS subscription URL, or Xray JSON.",
    "لینک یا JSON کانفیگ" to "Link or Xray JSON", "چسباندن از حافظه" to "Paste from clipboard", "چسباندن از کلیپ‌بورد" to "Paste from clipboard", "افزودن" to "Add", "انصراف" to "Cancel",
    "سرور اضافه شد." to "Location added.", "متنی در حافظهٔ موقت نیست." to "Clipboard is empty.", "لینک یا کانفیگ را وارد کن." to "Enter a link or configuration.",
    "حساب من" to "My account", "وضعیت حساب و پروفایل‌های این دستگاه" to "Account status and profiles on this device",
    "حساب سرویس نورا" to "Nora service account", "ورود حسابی تنظیم نشده" to "Account sign-in is not configured",
    "نمایش سهمیه و انتخاب لوکیشن‌های سرویس به API حساب نورا نیاز دارد. فعلاً می‌توانی کانفیگ‌های Xray خودت را وارد کنی." to "Quota and service locations need the Nora account API. For now, you can import your own Xray profiles.",
    "پروفایل‌های این دستگاه" to "Profiles on this device", "تعداد ذخیره‌شده" to "Saved profiles", "پروفایل انتخاب‌شده" to "Selected profile",
    "کانفیگ‌ها روی همین دستگاه نگهداری می‌شوند." to "Configurations are stored on this device.", "مدیریت سرورها" to "Manage locations",
    "گزارش فعالیت" to "Activity log", "رویدادهای وضعیت اتصال در این اجرا" to "Connection status events from this session",
    "پاک‌کردن" to "Clear", "گزارشی نیست" to "No activity yet", "پس از تغییر وضعیت اتصال، رویدادها اینجا نمایش داده می‌شوند." to "Connection events will appear here.",
    "حریم خصوصی" to "Privacy", "پروفایل‌ها به‌صورت رمزگذاری‌شده روی دستگاه ذخیره می‌شوند. حساب کاربری یا ابزار تحلیل آماری در این نسخه وجود ندارد." to "Profiles are encrypted on this device. This version has no account sign-in or analytics.",
    "اتصال" to "Connection", "تونل از سرویس VPN اندروید و هستهٔ Xray اجرا می‌شود. موقعیت و تأخیر فقط از دادهٔ کانفیگ قابل تشخیص است." to "The tunnel uses Android VPN and Xray. Location and latency depend on the imported profile.",
    "دربارهٔ Nora VPN" to "About Nora VPN", "Nora VPN یک کلاینت Xray است و سرور یا اشتراک اینترنتی ارائه نمی‌کند. برای اتصال، کانفیگ سرور خودت را وارد کن." to "Nora VPN is an Xray client and does not provide VPN servers or subscriptions. Import your own profile to connect.",
    "نسخه" to "Version", "نورا ۰٫۱ · رابط فارسی · هستهٔ Xray" to "Nora 0.1 · Xray client",
    "نورا سرور VPN ارائه نمی‌کند؛ اتصال با کانفیگی انجام می‌شود که خودت وارد می‌کنی." to "Nora does not provide VPN servers. Connect using your own Xray profile.",
    "سرورها" to "Locations", "پروفایل‌ها روی همین دستگاه نگهداری می‌شوند." to "Profiles are stored on this device.",
    "سرور انتخاب‌شده" to "Selected location", "برای انتخاب لمس کن" to "Tap to select", "حذف" to "Delete",
    "نمای کلی" to "Overview", "اتصال VPN، موقعیت‌ها و وضعیت را یک‌جا مدیریت کن." to "Manage your VPN connection, locations, and data at a glance.",
    "متصل" to "Connected", "قطع‌شده" to "Disconnected", "VPN سیستم" to "SYSTEM VPN", "پروکسی محلی" to "Local proxy",
    "آماده‌ای که وصل شوی؟" to "Ready when you are.", "با یک لمس به اتصال خصوصی‌تر برو." to "One click to a more private connection.",
    "تونل سیستم اندروید · Xray" to "Android system tunnel · Xray", "SOCKS5 محلی · بدون تغییر مسیر سیستم" to "Local SOCKS5 · system routes unchanged",
    "یک موقعیت انتخاب کن و بعد وصل شو." to "Choose a location and connect when ready.", "انتخاب موقعیت" to "Choose a location", "یک کانفیگ وارد کن" to "Import a profile",
    "موقعیت پیشنهادی" to "Recommended location", "موقعیت‌ها" to "Locations", "انتخاب یک موقعیت VPN برای اتصال." to "Choose a VPN location to connect.",
    "جستجوی کشور یا سرور" to "Search countries or locations", "پینگ همهٔ موقعیت‌ها" to "Ping all locations", "مرتب‌سازی: پینگ" to "Sort: ping",
    "مرتب‌سازی" to "Sort locations", "بر اساس کمترین تأخیر پروکسی اندازه‌گیری‌شده" to "Sorted by measured proxy delay", "برای مقایسه، پینگ سرورها را بگیر" to "Ping locations to compare",
    "پینگ همه" to "Ping all", "استفاده" to "Use", "بررسی" to "Check", "پروفایل واردشده" to "Imported profile",
    "کانفیگ رایگان" to "Free configurations", "دریافت و به‌روزرسانی فهرست کانفیگ‌های عمومی نورا" to "Fetch and update Nora's public configuration list", "دریافت" to "Get configs",
    "اشتراک‌ها" to "Subscriptions", "برای دریافت سرورهای تازه، اشتراک را به‌روزرسانی کن." to "Refresh a subscription to get the latest servers.",
    "انتخاب اشتراک" to "Choose subscription", "سرورهای دستی" to "Manual servers",
    "پینگ و اتصال" to "Ping and connect", "در حال سنجش پینگ" to "Measuring latency",
    "در این گروه سروری نیست." to "No servers in this group.", "هیچ سروری به پینگ پاسخ نداد." to "No server responded to the latency check.",
    "بعضی اشتراک‌ها وارد نشدند." to "Some subscriptions could not be imported.",
    "این اشتراک قبلاً اضافه شده است." to "This subscription is already saved.",
    "لینک، اشتراک HTTPS یا JSON را وارد کن. برای چند اشتراک، هر لینک را در یک خط بگذار." to "Enter a link, HTTPS subscription or JSON. For multiple subscriptions, put one URL per line.",
    "نشانی ذخیره‌شده روی این دستگاه" to "Address stored on this device", "به‌روزرسانی" to "Refresh", "ویرایش لینک" to "Edit link",
    "ویرایش لینک اشتراک" to "Edit subscription link", "نشانی جدید پس از دریافت موفق جایگزین می‌شود." to "The address is replaced after a successful fetch.",
    "لینک اشتراک HTTPS" to "HTTPS subscription link", "ذخیره و دریافت" to "Save and fetch",
    "اشتراک به‌روز شد." to "Subscription refreshed.", "لینک اشتراک به‌روزرسانی شد." to "Subscription link updated.",
    "کانفیگ رایگان هنوز تنظیم نشده است." to "Free configurations are not set up yet.", "دریافت بعضی اشتراک‌های رایگان انجام نشد." to "Some free subscriptions could not be fetched.",
    "کانفیگ رایگانی دریافت نشد." to "No free configurations were received.", "دریافت کانفیگ رایگان انجام نشد." to "Could not fetch free configurations.",
    "مسیریابی هوشمند" to "SMART ROUTING", "وضعیت زنده" to "LIVE STATUS", "هنوز متصل نیست" to "Not connected",
    "تونل روی این دستگاه فعال است." to "The tunnel is active on this device.", "موقعیت را انتخاب کن و هر وقت آماده بودی وصل شو." to "Choose a location and connect when you are ready.",
    "موقعیت" to "Location", "پروتکل" to "Protocol", "تونل فعال" to "Tunnel active", "متصل نیست" to "Not connected",
    "عیب‌یابی اتصال" to "Connection diagnostics", "گزارش فعالیت" to "Activity log", "رویدادهای اتصال ثبت می‌شوند؛ تاریخچهٔ مرور وب جمع‌آوری نمی‌شود." to "Connection events only. Browsing history is not collected.",
    "هنوز رویدادی ثبت نشده است." to "No connection events yet.", "پروفایل: " to "Profile: ", "پینگ TCP" to "TCP ping", "بدون پاسخ" to "Timed out",
    "تغییرات شبکه برای اتصال بعدی اعمال می‌شوند." to "Network changes apply to the next connection.", "ظاهر" to "Appearance", "نمای روشن یا تاریک را انتخاب کن." to "Choose a light or dark view.",
    "تم تاریک" to "Dark theme", "پوستهٔ روشن/تاریک نورا" to "Nora light or dark appearance", "زبان رابط" to "Language", "فارسی یا انگلیسی" to "Persian or English",
    "رنگ تأکیدی" to "Accent color", "برای دکمه‌ها، برجسته‌سازی و کنترل‌های فعال رنگ انتخاب کن." to "Choose a color for buttons, highlights and active controls.",
    "نارنجی" to "Orange", "طلایی" to "Gold", "آبی" to "Blue", "سبزآبی" to "Teal", "زمردی" to "Emerald", "قرمز" to "Red", "بنفش" to "Purple", "صورتی" to "Pink", "نیلی" to "Indigo", "فیروزه‌ای" to "Cyan",
    "روش اتصال و پراکسی محلی." to "Connection method and local proxy.", "MUX" to "MUX", "چند درخواست را روی یک اتصال پروکسی عبور بده." to "Send multiple proxy requests over one connection.",
    "فعال‌کردن MUX" to "Enable MUX", "تعداد اتصال‌های هم‌زمان" to "Concurrent connections", "از ۱ تا ۶۴ · مقدار پیشنهادی ۸" to "1 to 64 · recommended value: 8",
    "تعداد اتصال‌های هم‌زمان را برای اتصال بعدی تنظیم کن." to "Set the concurrent connection count for your next connection.",
    "MUX روی gRPC، XHTTP و VLESS Vision اعمال نمی‌شود تا از چندلایه‌شدن اتصال جلوگیری شود." to "MUX is skipped for gRPC, XHTTP, and VLESS Vision to avoid double multiplexing.",
    "قطعه‌سازی" to "Fragment", "تقسیم بسته‌های شروع اتصال TLS؛ برای بعضی شبکه‌ها کاربرد دارد." to "Fragment initial TLS traffic; useful on some networks.",
    "فعال‌کردن Fragment" to "Enable Fragment", "TLS hello" to "TLS hello", "بسته‌های ۱ تا ۳" to "Packets 1 to 3",
    "اندازهٔ قطعه‌ها (بایت)" to "Fragment length (bytes)", "فاصلهٔ قطعه‌ها (میلی‌ثانیه)" to "Fragment delay (ms)", "فرمت بازه، مثل 50-100" to "Range format, for example 50-100",
    "این گزینه در شروع اتصال بعدی روی کانفیگ‌های پشتیبانی‌شده اعمال می‌شود." to "This applies to supported profiles when the next connection starts.",
    "فرمت بازه، مثل 10-20" to "Range format, for example 10-20",
    "Fragment فقط روی پروفایل TLSدار اعمال می‌شود؛ در Reality حالت TLS hello به 1-3 تبدیل می‌شود." to "Fragment applies only to TLS profiles; Reality changes TLS hello to 1-3.",
    "مرتب‌سازی: پیش‌فرض" to "Sort: default", "مرتب‌سازی: نام" to "Sort: name", "مرتب‌سازی: کمترین پینگ" to "Sort: lowest ping",
    "پینگ را از داخل پروفایل Xray اندازه می‌گیریم؛ نتیجه، زمان پاسخ HTTP از سرور است." to "Latency is measured through the Xray profile as an HTTP response time.",
    "حالت فقط پراکسی" to "Proxy-only mode", "SOCKS5 محلی را باز می‌کند و مسیرهای سیستم را تغییر نمی‌دهد." to "Expose local SOCKS5 without changing system routes.",
    "نشانی پراکسی فقط روی همین دستگاه در دسترس است: 127.0.0.1" to "Local proxy address: 127.0.0.1", "درگاه SOCKS5" to "SOCKS5 port",
    "درگاه پیش‌فرض: 10808 · پس از تغییر، اتصال را دوباره برقرار کن." to "Default port: 10808 · reconnect after changing it.",
    "تونل‌سازی برنامه‌ها" to "Split tunneling", "انتخاب کن کدام برنامه‌ها از VPN استفاده کنند." to "Choose which apps use the VPN.",
    "فعال‌کردن split tunneling" to "Enable split tunneling", "برنامه‌های انتخابی را از مسیر VPN عبور بده." to "Route selected apps through the VPN.",
    "در حالت پراکسی، مسیر سیستم تغییر نمی‌کند." to "Proxy-only mode does not change system routes.",
    "همه به‌جز انتخابی" to "All except selected", "فقط انتخابی‌ها" to "Only selected", "فقط برنامه‌های انتخاب‌شده از VPN استفاده می‌کنند." to "Only selected apps use the VPN.",
    "برنامه‌های انتخاب‌شده از VPN خارج می‌مانند." to "Selected apps bypass the VPN.", "انتخاب برنامه‌ها · " to "Choose apps · ", "انتخاب برنامه‌ها" to "Choose apps",
    "جستجوی برنامه" to "Search apps", "ذخیره" to "Save", "حریم خصوصی" to "Privacy", "پروفایل‌ها به‌صورت رمزگذاری‌شده روی دستگاه ذخیره می‌شوند. نام برنامه‌ها فقط برای تنظیم split tunneling خوانده می‌شود." to "Profiles are encrypted on this device. App names are read only for split tunneling.",
    "نورا یک کلاینت Xray است و سرور یا اشتراک اینترنتی ارائه نمی‌کند. برای اتصال، کانفیگ خودت را وارد کن. · نسخهٔ ۰٫۱" to "Nora is an Xray client and does not provide VPN servers or subscriptions. Import your own profile. · Version 0.1",
    "نتیجه‌ای نیست" to "No results", "عبارت جستجو را تغییر بده." to "Try a different search.", "سرور انتخاب‌شده" to "Selected location", "موقعیت انتخاب‌شده" to "Selected location",
    "اتصال برقرار نشد" to "Connection failed", "قطع‌شده" to "Disconnected", "مرکز اتصال امن" to "SECURE CONNECTION CENTER",
    "موقعیت انتخاب‌شده" to "Selected location", "پینگ همهٔ موقعیت‌ها" to "Ping all locations", "پینگ واقعی" to "Real proxy delay",
    "پروفایل واردشده" to "Imported profile", "پینگ همهٔ سرورها" to "Ping all servers", "در حال راه‌اندازی پراکسی محلی" to "Starting local proxy",
    "اتصال برقرار شد" to "Connected", "درخواست اتصال شروع شد" to "Connection started", "اتصال قطع شد" to "Disconnected",
    "اجازهٔ اتصال VPN داده نشد." to "VPN permission was not granted.", "برای اتصال، اجازهٔ VPN لازم است." to "VPN permission is required to connect.",
    "پروفایل حذف شد." to "Profile removed.", "اول یک سرور اضافه کن." to "Add a location first.", "کد QR سرور را روبه‌روی دوربین بگیر" to "Point the camera at the server QR code",
    "لینک تکی، نشانی اشتراک HTTPS یا JSON کانفیگ Xray را وارد کن." to "Enter a server link, HTTPS subscription URL, or Xray JSON.",
    "لینک یا JSON کانفیگ" to "Link or Xray JSON", "متنی در حافظهٔ موقت نیست." to "Clipboard is empty.", "لینک یا کانفیگ را وارد کن." to "Enter a link or configuration.",
    "پروفایل Xray ذخیره‌شده" to "Saved Xray profile", "انتخاب سرور" to "Choose a location", "افزودن سرور" to "Add location",
    "جستجو" to "Search", "بدون پاسخ" to "Timed out", "پینگ TCP" to "TCP ping", "در حال اتصال" to "Connecting",
    "حساب سرویس نورا" to "Nora service account", "نمایش سهمیه و انتخاب لوکیشن‌های سرویس به API حساب نورا نیاز دارد. فعلاً می‌توانی کانفیگ‌های Xray خودت را وارد کنی." to "Quota and service locations need the Nora account API. For now, import your own Xray profiles."
)

@Composable
private fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    MaterialText(
        text = tr(text),
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        letterSpacing = letterSpacing,
        lineHeight = lineHeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = NoraFontFamily)
    )
}

class MainActivity : ComponentActivity() {
    private lateinit var qrLauncher: ActivityResultLauncher<ScanOptions>
    private lateinit var vpnPermissionLauncher: ActivityResultLauncher<Intent>
    private var pendingProfile: ServerProfile? = null
    private var scannedLinkHandler: ((String) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NoraPreferences.load(this)
        NoraState.restoreSessionStats(this)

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
            val colors = if (NoraPreferences.darkTheme) darkColorScheme(
                primary = NoraAccent,
                onPrimary = Color.White,
                secondary = NoraGreen,
                onSecondary = Color(0xFF0D1117),
                background = NoraBackground,
                onBackground = NoraInk,
                surface = NoraSurface,
                onSurface = NoraInk,
                outline = NoraLine
            ) else lightColorScheme(
                primary = NoraAccent,
                onPrimary = Color.White,
                secondary = NoraGreen,
                onSecondary = Color.White,
                background = NoraBackground,
                onBackground = NoraInk,
                surface = NoraSurface,
                onSurface = NoraInk,
                outline = NoraLine
            )
            MaterialTheme(colorScheme = colors) {
                SideEffect {
                    val dark = NoraPreferences.darkTheme
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (NoraPreferences.language == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
                ) {
                    val context = this@MainActivity
                    var profiles by remember { mutableStateOf(ProfileStore.load(context)) }
                    var subscriptionSources by remember { mutableStateOf(SubscriptionStore.load(context)) }
                    var serverGroup by rememberSaveable { mutableStateOf(ALL_SERVERS) }
                    var refreshingSubscriptionIds by remember { mutableStateOf<Set<String>>(emptySet()) }
                    var loadingFreeConfigs by remember { mutableStateOf(false) }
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

                    var coreChoices by remember { mutableStateOf<List<PendingCoreImport>>(emptyList()) }
                    fun applyImport(choice: PendingCoreImport) {
                        val imported = choice.profiles
                        val addedSources = choice.sources
                        profiles = ProfileStore.append(context, profiles, imported)
                        subscriptionSources = SubscriptionStore.merge(subscriptionSources, addedSources)
                        SubscriptionStore.save(context, subscriptionSources)
                        selectedId = ProfileStore.selectedId(context)
                        serverGroup = addedSources.firstOrNull()?.id ?: MANUAL_SERVERS
                        coreChoices = emptyList()
                        val message = if (imported.size == 1) "سرور اضافه شد." else imported.size.toString() + " سرور اضافه شد."
                        scope.launch { snackbarHost.showSnackbar(tr(message)) }
                    }

                    val importHandler: (String) -> Unit = { raw ->
                        scope.launch {
                            try {
                                val lines = raw.lineSequence().map(String::trim).filter(String::isNotEmpty).distinct().toList()
                                val subscriptionLinks = lines.size > 1 && lines.all { it.startsWith("https://", true) }
                                val inputs = if (subscriptionLinks) lines else listOf(raw.trim())
                                val knownSources = subscriptionSources.associateBy { it.url }
                                val choices = withContext(Dispatchers.IO) {
                                    val imported = inputs.map { input ->
                                        input to runCatching { ProfileImporter.parse(input, knownSources[input]?.id) }
                                    }
                                    val total = imported.sumOf { (_, result) -> result.getOrNull()?.size ?: 0 }
                                    if (total == 0) throw imported.first().second.exceptionOrNull()
                                        ?: IllegalArgumentException("واردکردن کانفیگ انجام نشد.")
                                    ProfileCore.entries.filter { CoreProcess.available(context, it) }.mapNotNull { core ->
                                        val matches = imported.mapNotNull { (input, result) ->
                                            val list = result.getOrNull().orEmpty().mapNotNull { ProfileFormats.convert(it, core) }
                                            if (list.isEmpty()) null else input to list
                                        }
                                        val profiles = matches.flatMap { it.second }
                                        if (profiles.isEmpty()) return@mapNotNull null
                                        val sources = matches.mapNotNull source@ { (input, list) ->
                                            if (!input.startsWith("https://", true)) return@source null
                                            val id = list.first().subscriptionId ?: return@source null
                                            val source = knownSources[input] ?: SubscriptionSource(id, subscriptionTitle(input), input)
                                            source.copy(coreId = core.id)
                                        }
                                        PendingCoreImport(core, profiles, sources, total)
                                    }
                                }
                                if (choices.isEmpty()) error(profileLabel(
                                    "هستهٔ سازگار با این ورودی در این نسخهٔ برنامه موجود نیست.",
                                    "No compatible core for this input is installed in this build."
                                ))
                                if (choices.size == 1 && !inputs.any { it.startsWith("https://", true) } &&
                                    choices.single().profiles.size == choices.single().total
                                ) applyImport(choices.single()) else coreChoices = choices
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                snackbarHost.showSnackbar(
                                    tr(error.message?.take(160) ?: "واردکردن کانفیگ انجام نشد.")
                                )
                            }
                        }
                    }
                    val refreshSubscription: (SubscriptionSource) -> Unit = { source ->
                        if (source.id !in refreshingSubscriptionIds) {
                            refreshingSubscriptionIds = refreshingSubscriptionIds + source.id
                            scope.launch {
                                try {
                                    val imported = withContext(Dispatchers.IO) {
                                        ProfileImporter.parseForCore(source.url, source.id, source.coreId)
                                    }
                                    profiles = ProfileStore.append(context, profiles, imported)
                                    selectedId = ProfileStore.selectedId(context)
                                    snackbarHost.showSnackbar("اشتراک به‌روز شد؛ ${imported.size} سرور بررسی شد.")
                                } catch (error: Exception) {
                                    snackbarHost.showSnackbar(error.message?.take(160) ?: "به‌روزرسانی اشتراک انجام نشد.")
                                } finally {
                                    refreshingSubscriptionIds = refreshingSubscriptionIds - source.id
                                }
                            }
                        }
                    }
                    val updateSubscription: (SubscriptionSource, String) -> Unit = { source, newUrl ->
                        if (source.id !in refreshingSubscriptionIds) {
                            refreshingSubscriptionIds = refreshingSubscriptionIds + source.id
                            scope.launch {
                                try {
                                    val updatedUrl = newUrl.trim()
                                    require(subscriptionSources.none { it.id != source.id && it.url == updatedUrl }) {
                                        tr("این اشتراک قبلاً اضافه شده است.")
                                    }
                                    val imported = withContext(Dispatchers.IO) {
                                        ProfileImporter.parseForCore(updatedUrl, source.id, source.coreId)
                                    }
                                    profiles = ProfileStore.append(context, profiles, imported)
                                    selectedId = ProfileStore.selectedId(context)
                                    subscriptionSources = SubscriptionStore.merge(
                                        subscriptionSources,
                                        listOf(source.copy(title = subscriptionTitle(updatedUrl), url = updatedUrl))
                                    )
                                    SubscriptionStore.save(context, subscriptionSources)
                                    snackbarHost.showSnackbar("لینک اشتراک به‌روزرسانی شد.")
                                } catch (error: Exception) {
                                    snackbarHost.showSnackbar(error.message?.take(160) ?: "به‌روزرسانی لینک انجام نشد.")
                                } finally {
                                    refreshingSubscriptionIds = refreshingSubscriptionIds - source.id
                                }
                            }
                        }
                    }
                    val loadFreeConfigs: () -> Unit = {
                        if (!loadingFreeConfigs) {
                            loadingFreeConfigs = true
                            scope.launch {
                                try {
                                    val result = withContext(Dispatchers.IO) {
                                        val catalog = FreeConfigRepository.fetchCatalog()
                                        val catalogIds = catalog.map { "free:${it.id}" }.toSet()
                                        val imported = mutableListOf<ServerProfile>()
                                        var failedSources = 0
                                        catalog.forEach { source ->
                                            try {
                                                imported += ProfileImporter.parse(source.url, "free:${source.id}")
                                            } catch (_: Exception) {
                                                failedSources++
                                            }
                                        }
                                        require(imported.size <= 200) { "فهرست رایگان بیشتر از ۲۰۰ سرور دارد." }
                                        Triple(catalogIds, imported, failedSources)
                                    }
                                    val (catalogIds, imported, failedSources) = result
                                    val staleIds = profiles.mapNotNull { it.subscriptionId }
                                        .filter { it.startsWith("free:") && it !in catalogIds }
                                        .toSet()
                                    if (imported.isNotEmpty()) profiles = ProfileStore.append(context, profiles, imported)
                                    profiles = ProfileStore.removeSubscriptions(context, profiles, staleIds)
                                    selectedId = ProfileStore.selectedId(context)
                                    if (imported.isNotEmpty()) serverGroup = FREE_SERVERS
                                    when {
                                        catalogIds.isEmpty() -> snackbarHost.showSnackbar(tr("کانفیگ رایگان هنوز تنظیم نشده است."))
                                        failedSources > 0 -> snackbarHost.showSnackbar(tr("دریافت بعضی اشتراک‌های رایگان انجام نشد."))
                                        imported.isNotEmpty() -> snackbarHost.showSnackbar(tr("${imported.size} کانفیگ رایگان اضافه یا به‌روز شد."))
                                        else -> snackbarHost.showSnackbar("کانفیگ رایگانی دریافت نشد.")
                                    }
                                } catch (error: Exception) {
                                    snackbarHost.showSnackbar(error.message?.take(160) ?: "دریافت کانفیگ رایگان انجام نشد.")
                                } finally {
                                    loadingFreeConfigs = false
                                }
                            }
                        }
                    }
                    scannedLinkHandler = importHandler
                    if (coreChoices.isNotEmpty()) {
                        CoreImportDialog(coreChoices, onChoose = ::applyImport, onDismiss = { coreChoices = emptyList() })
                    }

                    NoraApp(
                        profiles = profiles,
                        selectedId = selectedId,
                        status = status,
                        activeProfile = activeProfile,
                        statusMessage = statusMessage,
                        subscriptionSources = subscriptionSources,
                        serverGroup = serverGroup,
                        onGroupChange = { serverGroup = it },
                        refreshingSubscriptionIds = refreshingSubscriptionIds,
                        loadingFreeConfigs = loadingFreeConfigs,
                        snackbarHost = snackbarHost,
                        onSelectProfile = { profile ->
                            selectedId = profile.id
                            ProfileStore.select(context, profile.id)
                        },
                        onRemoveProfiles = { ids ->
                            runCatching { ProfileStore.remove(context, profiles, ids) }
                                .onSuccess {
                                    profiles = it
                                    selectedId = ProfileStore.selectedId(context)
                                    ProfileProbeState.latencies = ProfileProbeState.latencies - ids
                                }.onFailure {
                                    scope.launch { snackbarHost.showSnackbar(tr("تغییرات ذخیره نشد. دوباره تلاش کن.")) }
                                }
                        },
                        onEditProfile = { original, updated ->
                            profiles = ProfileStore.replace(context, profiles, original, updated)
                            if (original.outboundJson != updated.outboundJson) {
                                ProfileProbeState.latencies = ProfileProbeState.latencies - original.id
                            }
                        },
                        onImport = importHandler,
                        onAddManual = { profile ->
                            val core = ProfileCore.forOutbound(org.json.JSONObject(profile.outboundJson))
                            applyImport(PendingCoreImport(core, listOf(profile), emptyList(), 1))
                        },
                        onRefreshSubscription = refreshSubscription,
                        onUpdateSubscription = updateSubscription,
                        onLoadFreeConfigs = loadFreeConfigs,
                        onScan = {
                            val options = ScanOptions()
                                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                .setPrompt("کد QR سرور را روبه‌روی دوربین بگیر")
                                .setBeepEnabled(false)
                                .setOrientationLocked(false)
                            qrLauncher.launch(options)
                        },
                        onConnect = { profile ->
                            if (pendingProfile == null && NoraState.status.value != VpnStatus.CONNECTING &&
                                NoraState.status.value != VpnStatus.CONNECTED
                            ) {
                                selectedId = profile.id
                                ProfileStore.select(context, profile.id)
                                if (NoraPreferences.proxyOnly) startVpnService(profile) else requestVpnPermission(profile)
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
            .putExtra(NoraVpnService.EXTRA_PROXY_ONLY, NoraPreferences.proxyOnly)
            .putExtra(NoraVpnService.EXTRA_SPLIT_MODE, NoraPreferences.splitMode)
            .putStringArrayListExtra(NoraVpnService.EXTRA_SPLIT_PACKAGES, ArrayList(NoraPreferences.splitPackages))
            .putExtra(NoraVpnService.EXTRA_SOCKS_PORT, NoraPreferences.socksPort)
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
    subscriptionSources: List<SubscriptionSource>,
    serverGroup: String,
    onGroupChange: (String) -> Unit,
    refreshingSubscriptionIds: Set<String>,
    loadingFreeConfigs: Boolean,
    snackbarHost: SnackbarHostState,
    onSelectProfile: (ServerProfile) -> Unit,
    onRemoveProfiles: (Set<String>) -> Unit,
    onEditProfile: (ServerProfile, ServerProfile) -> Unit,
    onImport: (String) -> Unit,
    onAddManual: (ServerProfile) -> Unit,
    onRefreshSubscription: (SubscriptionSource) -> Unit,
    onUpdateSubscription: (SubscriptionSource, String) -> Unit,
    onLoadFreeConfigs: () -> Unit,
    onScan: () -> Unit,
    onConnect: (ServerProfile) -> Unit,
    onDisconnect: () -> Unit,
    onMessage: (String) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var showImportDialog by rememberSaveable { mutableStateOf(false) }
    var inputValue by remember { mutableStateOf("") }
    var showManualCore by remember { mutableStateOf(false) }
    var manualDraft by remember { mutableStateOf<ServerProfile?>(null) }
    var pingGeneration by rememberSaveable { mutableStateOf(0) }
    var probeJob by remember { mutableStateOf<Job?>(null) }
    val measuring = probeJob != null
    val groupProfiles = remember(profiles, serverGroup) {
        when (serverGroup) {
            ALL_SERVERS -> profiles
            MANUAL_SERVERS -> profiles.filter { it.subscriptionId == null }
            FREE_SERVERS -> profiles.filter { it.subscriptionId?.startsWith("free:") == true }
            else -> profiles.filter { it.subscriptionId == serverGroup }
        }
    }
    val selectedProfile = remember(profiles, selectedId) { profiles.firstOrNull { it.id == selectedId } }
    val currentGroup by rememberUpdatedState(serverGroup)
    val currentGroupProfiles by rememberUpdatedState(groupProfiles)
    val currentSelection by rememberUpdatedState(selectedId)
    val connectProfile by rememberUpdatedState(onConnect)
    val activityEvents = remember { mutableStateListOf<String>() }
    val probeContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    fun pingLocations(targets: List<ServerProfile>, connectBest: Boolean) {
        if (probeJob != null) return
        if (targets.isEmpty() || status == VpnStatus.CONNECTED || status == VpnStatus.CONNECTING) {
            val message = if (targets.isEmpty()) "در این گروه سروری نیست."
            else "برای پینگ واقعی، اتصال نورا را موقتاً قطع کن."
            scope.launch { snackbarHost.showSnackbar(tr(message)) }
            return
        }
        val targetGroup = serverGroup
        val initialSelection = selectedId
        val ids = targets.mapTo(hashSetOf()) { it.id }
        pingGeneration++
        ProfileProbeState.latencies = ProfileProbeState.latencies - ids
        ProfileProbeState.pendingIds = ids
        probeJob = scope.launch {
            var message: String? = null
            try {
                val measured = ProfileProbe.measureAll(probeContext, targets) { batch ->
                    ProfileProbeState.latencies = ProfileProbeState.latencies + batch
                    ProfileProbeState.pendingIds = ProfileProbeState.pendingIds - batch.keys
                }
                message = measured.message
                if (connectBest && message == null && targetGroup == currentGroup &&
                    initialSelection == currentSelection
                ) {
                    val best = currentGroupProfiles.asSequence()
                        .mapNotNull { profile -> measured.latencies[profile.id]?.let { profile to it } }
                        .minByOrNull { it.second }
                    if (best != null) connectProfile(best.first)
                    else message = "هیچ سروری به پینگ پاسخ نداد."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message = "سنجش واقعی انجام نشد."
            } finally {
                probeJob = null
                ProfileProbeState.pendingIds = emptySet()
            }
            message?.let { snackbarHost.showSnackbar(tr(it)) }
        }
    }
    val pingAllLocations = { pingLocations(groupProfiles, connectBest = false) }
    val pingAndConnect = { pingLocations(groupProfiles, connectBest = true) }
    val pingOneLocation: (ServerProfile) -> Unit = { pingLocations(listOf(it), connectBest = false) }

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
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            val tabs = listOf(
                Icons.Filled.Home to "خانه",
                Icons.Filled.Public to "سرورها",
                Icons.Filled.Person to "حساب",
                Icons.Filled.Settings to "تنظیمات",
                Icons.Filled.History to "گزارش"
            )
            NavigationBar(
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                containerColor = NoraSurface,
                contentColor = NoraInk
            ) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.first, contentDescription = null, modifier = Modifier.size(21.dp)) },
                        label = { Text(tab.second, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, fontWeight = if (selectedTab == index) FontWeight.SemiBold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NoraAccent,
                            selectedTextColor = NoraAccent,
                            indicatorColor = NoraAccentSoft,
                            unselectedIconColor = NoraMuted,
                            unselectedTextColor = NoraMuted
                        )
                    )
                }
            }
        }
    ) { padding ->
        val pageModifier = Modifier.padding(padding).consumeWindowInsets(padding)
        when (selectedTab) {
            0 -> HomeScreen(
                modifier = pageModifier,
                profiles = profiles,
                groupProfiles = groupProfiles,
                selectedProfile = selectedProfile,
                status = status,
                activeProfile = activeProfile,
                statusMessage = statusMessage,
                activityEvents = activityEvents,
                onConnect = {
                    if (selectedProfile != null) onConnect(selectedProfile)
                    else selectedTab = 1
                },
                onDisconnect = onDisconnect,
                onOpenServers = { selectedTab = 1 },
                onPing = pingOneLocation,
                onPingAll = pingAndConnect,
                measuring = measuring,
                onOpenActivity = { selectedTab = 4 },
                onOpenImport = {
                    inputValue = ""
                    showImportDialog = true
                },
                onScan = onScan
            )
            1 -> ServersScreen(
                modifier = pageModifier,
                profiles = groupProfiles,
                allProfiles = profiles,
                subscriptionSources = subscriptionSources,
                serverGroup = serverGroup,
                onGroupChange = onGroupChange,
                pingGeneration = pingGeneration,
                measuring = measuring,
                refreshingSubscriptionIds = refreshingSubscriptionIds,
                loadingFreeConfigs = loadingFreeConfigs,
                selectedId = selectedId,
                onSelect = { profile ->
                    probeJob?.cancel()
                    onSelectProfile(profile)
                },
                onRemove = onRemoveProfiles,
                onEdit = onEditProfile,
                onStopPing = { probeJob?.cancel() },
                onPing = pingOneLocation,
                onPingAll = pingAllLocations,
                onOpenImport = {
                    inputValue = ""
                    showImportDialog = true
                },
                onRefreshSubscription = onRefreshSubscription,
                onUpdateSubscription = onUpdateSubscription,
                onLoadFreeConfigs = onLoadFreeConfigs,
                onScan = onScan
            )
            2 -> AccountScreen(
                modifier = pageModifier,
                profiles = profiles,
                selectedProfile = selectedProfile,
                onOpenServers = { selectedTab = 1 }
            )
            3 -> SettingsScreen(pageModifier)
            else -> ActivityScreen(
                modifier = pageModifier,
                events = activityEvents,
                onClear = { activityEvents.clear() }
            )
        }
    }

    if (showManualCore) {
        ManualCoreDialog(onChoose = { manualDraft = it; showManualCore = false }, onDismiss = { showManualCore = false })
    }
    manualDraft?.let { draft ->
        ProfileParameterEditor(profile = draft, onSave = { _, profile -> onAddManual(profile) },
            onDismiss = { manualDraft = null })
    }

    if (showImportDialog) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("افزودن سرور", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        profileLabel("لینک، اشتراک HTTPS، JSON یا YAML را وارد کن. هر اشتراک را در یک خط بنویس.",
                            "Enter a link, an HTTPS subscription, JSON or YAML. Enter each subscription on its own line."),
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
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val pasted = clipboard.primaryClip
                                ?.getItemAt(0)
                                ?.coerceToText(context)
                                ?.toString()
                                .orEmpty()
                            if (pasted.isBlank()) onMessage("متنی در حافظهٔ موقت نیست.")
                            else inputValue = pasted
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        border = BorderStroke(1.dp, NoraLine),
                        shape = RoundedCornerShape(13.dp)
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = NoraAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("چسباندن از کلیپ‌بورد", color = NoraInk)
                    }
                    TextButton(onClick = {
                        showImportDialog = false
                        showManualCore = true
                    }) { Text(profileLabel("افزودن دستی", "Add manually")) }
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
    groupProfiles: List<ServerProfile>,
    selectedProfile: ServerProfile?,
    status: VpnStatus,
    activeProfile: String?,
    statusMessage: String?,
    activityEvents: List<String>,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenServers: () -> Unit,
    onPing: (ServerProfile) -> Unit,
    onPingAll: () -> Unit,
    measuring: Boolean,
    onOpenActivity: () -> Unit,
    onOpenImport: () -> Unit,
    onScan: () -> Unit
) {
    val displayedProfile = if (status == VpnStatus.CONNECTED) {
        profiles.firstOrNull { it.name == activeProfile } ?: selectedProfile
    } else selectedProfile
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { BrandHeader() }
        item {
            SectionHeading(
                title = "نمای کلی",
                subtitle = "اتصال VPN، موقعیت‌ها و وضعیت را یک‌جا مدیریت کن."
            )
        }
        item {
            ConnectionCard(
                status = status,
                profile = displayedProfile,
                latencyMs = displayedProfile?.let { ProfileProbeState.latencies[it.id] },
                isPinging = displayedProfile?.id?.let { it in ProfileProbeState.pendingIds } ?: false,
                measuring = measuring,
                statusMessage = statusMessage,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onSelectLocation = onOpenServers,
                onPing = { displayedProfile?.let(onPing) },
                proxyOnly = NoraPreferences.proxyOnly
            )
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
        item { ConnectionDetailsCard(status, profiles.size, displayedProfile) }
        item { RecommendedLocationCard(groupProfiles, measuring, onPingAll) }
        item { PrivacyNote() }
        item { ConnectionUsageCard() }
        item { ActivityDiagnosticsCard(activityEvents, onOpenActivity) }
    }
}

@Composable
private fun BrandHeader() {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.ic_nora),
            contentDescription = null,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Nora VPN", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("اتصال خصوصی", fontSize = 9.sp, color = NoraMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { NoraPreferences.setDarkTheme(context, !NoraPreferences.darkTheme) }) {
                Text(if (NoraPreferences.darkTheme) "☼" else "☾", fontSize = 20.sp, color = NoraMuted)
            }
            IconButton(onClick = {
                NoraPreferences.setLanguage(context, if (NoraPreferences.language == "fa") "en" else "fa")
            }) {
                Text(if (NoraPreferences.language == "fa") "EN" else "فا", fontSize = 11.sp, color = NoraAccent, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ConnectionCard(
    status: VpnStatus,
    profile: ServerProfile?,
    latencyMs: Long?,
    isPinging: Boolean,
    measuring: Boolean,
    statusMessage: String?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSelectLocation: () -> Unit,
    onPing: () -> Unit,
    proxyOnly: Boolean
) {
    val isConnected = status == VpnStatus.CONNECTED
    val isConnecting = status == VpnStatus.CONNECTING
    val title = when (status) {
        VpnStatus.CONNECTED -> "متصل"
        VpnStatus.CONNECTING -> "در حال اتصال"
        VpnStatus.ERROR -> "اتصال برقرار نشد"
        VpnStatus.DISCONNECTED -> if (measuring) "در حال سنجش پینگ" else "قطع‌شده"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = NoraSurface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 17.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (proxyOnly) "پروکسی محلی" else "VPN سیستم", fontSize = 10.sp, color = NoraMuted, letterSpacing = 1.1.sp,
                    modifier = Modifier.border(1.dp, NoraLine, RoundedCornerShape(9.dp)).padding(horizontal = 9.dp, vertical = 6.dp))
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (isConnected) NoraGreen else NoraMuted))
                Spacer(Modifier.width(6.dp))
                Text(title, color = if (isConnected) NoraGreen else NoraMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(4.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier.size(174.dp).drawBehind {
                        val radius = size.minDimension / 2f
                        repeat(3) { index ->
                            drawCircle(
                                color = (if (isConnected) NoraGreen else NoraAccent).copy(alpha = 0.16f - index * 0.025f),
                                radius = radius * (0.94f - index * 0.16f),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        drawCircle(
                            color = NoraAccent,
                            radius = 3.dp.toPx(),
                            center = Offset(radius * 0.26f, radius * 0.22f)
                        )
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.size(96.dp)
                            .border(2.dp, if (isConnected) NoraGreen else NoraAccent, CircleShape)
                            .clip(CircleShape)
                            .background(if (isConnected) NoraGreen else NoraAccentSoft)
                            .clickable(enabled = !isConnecting && !measuring) { if (isConnected) onDisconnect() else onConnect() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isConnecting || measuring) CircularProgressIndicator(color = NoraAccent, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                        else Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = null,
                            tint = if (isConnected) Color.White else NoraAccent,
                            modifier = Modifier.size(46.dp)
                        )
                    }
                }
            }
            SelectedServerCard(profile, latencyMs, isPinging, onSelectLocation, onPing)
            Spacer(Modifier.height(13.dp))
            Text(if (isConnected) "اتصال برقرار است" else "آماده‌ای که وصل شوی؟", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = NoraInk, textAlign = TextAlign.Center)
            Text("با یک لمس به اتصال خصوصی‌تر برو.", color = NoraMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(13.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(NoraLine))
            Spacer(Modifier.height(9.dp))
            Text(if (proxyOnly) "SOCKS5 محلی · بدون تغییر مسیر سیستم" else "تونل سیستم اندروید · Xray", fontSize = 11.sp, color = NoraMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(
                if (profile == null) "یک موقعیت انتخاب کن و بعد وصل شو." else "پروفایل: " + profile.name,
                fontSize = 11.sp,
                color = NoraMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            if (!statusMessage.isNullOrBlank() && status == VpnStatus.ERROR) {
                Spacer(Modifier.height(10.dp))
                Text(statusMessage, fontSize = 12.sp, color = NoraRed)
            }
        }
    }
}

@Composable
private fun SelectedServerCard(
    profile: ServerProfile?,
    latencyMs: Long?,
    isPinging: Boolean,
    onClick: () -> Unit,
    onPing: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, NoraLine),
        colors = CardDefaults.cardColors(containerColor = NoraSurfaceRaised)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(NoraAccentSoft),
                contentAlignment = Alignment.Center
            ) { Text(countryFlag(profile?.name), color = NoraAccent, fontSize = 20.sp) }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(profile?.name ?: "انتخاب موقعیت", color = NoraInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(remember(profile) { profileProtocol(profile) } ?: "یک کانفیگ وارد کن", color = NoraMuted, fontSize = 10.sp)
            }
            Box(Modifier.clip(RoundedCornerShape(9.dp)).background(NoraSurface).padding(horizontal = 7.dp, vertical = 6.dp)) {
                Text(
                    when {
                        isPinging -> "…"
                        latencyMs != null -> "$latencyMs ms"
                        profile != null && ProfileProbeState.latencies.containsKey(profile.id) -> "Timeout"
                        else -> "– ms"
                    },
                    color = NoraMuted,
                    fontSize = 10.sp
                )
            }
            Spacer(Modifier.width(6.dp))
            TextButton(onClick = onPing, enabled = profile != null && !isPinging, contentPadding = PaddingValues(5.dp)) {
                if (isPinging) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NoraAccent, strokeWidth = 2.dp)
                else Icon(Icons.Filled.MonitorHeart, contentDescription = null, tint = NoraAccent, modifier = Modifier.size(20.dp))
            }
            Text("›", color = NoraMuted, fontSize = 23.sp)
        }
    }
}

private fun countryFlag(name: String?): String = when {
    name.isNullOrBlank() -> "⊕"
    name.contains("finland", true) || name.contains("فنلاند") -> "🇫🇮"
    name.contains("germany", true) || name.contains("آلمان") -> "🇩🇪"
    name.contains("netherlands", true) || name.contains("هلند") -> "🇳🇱"
    name.contains("turkey", true) || name.contains("ترکیه") -> "🇹🇷"
    name.contains("sweden", true) || name.contains("سوئد") -> "🇸🇪"
    name.contains("france", true) || name.contains("فرانسه") -> "🇫🇷"
    name.contains("uk", true) || name.contains("britain", true) || name.contains("انگلیس") -> "🇬🇧"
    name.contains("usa", true) || name.contains("united states", true) || name.contains("آمریکا") -> "🇺🇸"
    else -> "⌖"
}

@Composable
private fun ConnectionDetailsCard(status: VpnStatus, profileCount: Int, profile: ServerProfile?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NoraSurface)
    ) {
        Column(modifier = Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("جزئیات اتصال", modifier = Modifier.weight(1f), color = NoraInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("وضعیت زنده", color = NoraAccent, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.border(1.dp, NoraAccentSoft, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp))
            }
            Card(colors = CardDefaults.cardColors(containerColor = NoraSurfaceRaised), shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (status == VpnStatus.CONNECTED) "✓" else "◇", color = if (status == VpnStatus.CONNECTED) NoraGreen else NoraMuted, fontSize = 22.sp)
                    Spacer(Modifier.width(11.dp))
                    Column {
                        Text(when (status) {
                            VpnStatus.CONNECTED -> "متصل"
                            VpnStatus.CONNECTING -> "در حال اتصال"
                            VpnStatus.ERROR -> "اتصال برقرار نشد"
                            VpnStatus.DISCONNECTED -> "هنوز متصل نیست"
                        }, color = NoraInk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(if (status == VpnStatus.CONNECTED) "تونل روی این دستگاه فعال است." else "موقعیت را انتخاب کن و هر وقت آماده بودی وصل شو.", color = NoraMuted, fontSize = 11.sp)
                    }
                }
            }
            DetailRow("IPv4", if (status == VpnStatus.CONNECTED) "تونل فعال" else "متصل نیست")
            DetailRow("IPv6", if (status == VpnStatus.CONNECTED) "تونل فعال" else "متصل نیست")
            DetailRow("موقعیت", profile?.name ?: "–")
            DetailRow("پروتکل", profileProtocol(profile) ?: "–")
        }
    }
}

private fun profileProtocol(profile: ServerProfile?): String? = runCatching {
    val protocol = profile?.let { org.json.JSONObject(it.outboundJson).optString("protocol") }
    when (protocol?.lowercase(Locale.ROOT)) {
        null, "" -> null
        "shadowsocks" -> "Shadowsocks"
        "vmess" -> "VMess"
        "hysteria", "hysteria2", "hy2" -> "Hysteria 2"
        "trojan" -> "Trojan"
        "wireguard" -> "WireGuard"
        else -> protocol?.uppercase(Locale.ROOT)
    }
}.getOrNull()

@Composable
private fun RecommendedLocationCard(
    profiles: List<ServerProfile>,
    measuring: Boolean,
    onPingAll: () -> Unit
) {
    val fastest = profiles.mapNotNull { profile ->
        ProfileProbeState.latencies[profile.id]?.let { profile to it }
    }.minByOrNull { it.second }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, NoraLine),
        colors = CardDefaults.cardColors(containerColor = NoraSurface)
    ) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("مسیریابی هوشمند", color = NoraAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("موقعیت پیشنهادی", color = NoraInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        fastest?.first?.name ?: "برای مقایسه، پینگ سرورها را بگیر",
                        color = NoraMuted,
                        fontSize = 11.sp
                    )
                    if (fastest != null) Text("پینگ واقعی: ${fastest.second} ms", color = NoraMuted, fontSize = 10.sp)
                }
                OutlinedButton(
                    onClick = onPingAll,
                    enabled = profiles.isNotEmpty() && !measuring,
                    border = BorderStroke(1.dp, NoraLine),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("پینگ و اتصال", color = NoraAccent, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun ConnectionUsageCard() {
    val stats = NoraState.sessionStats.collectAsState().value
    val downloaded = formatBytes(stats.downloadedBytes)
    val uploaded = formatBytes(stats.uploadedBytes)
    val total = if (stats.downloadedBytes != null && stats.uploadedBytes != null) {
        formatBytes(stats.downloadedBytes + stats.uploadedBytes)
    } else "—"
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, NoraLine),
        colors = CardDefaults.cardColors(containerColor = NoraSurface)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                "حجم و زمان اتصال",
                color = NoraInk,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 17.dp, top = 17.dp, end = 17.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                UsageStatCell(
                    title = "دریافت‌شده",
                    value = downloaded,
                    caption = "این نشست",
                    icon = Icons.Filled.ArrowDownward,
                    modifier = Modifier.weight(1f)
                )
                Box(Modifier.width(1.dp).height(126.dp).background(NoraLine))
                UsageStatCell(
                    title = "ارسال‌شده",
                    value = uploaded,
                    caption = "این نشست",
                    icon = Icons.Filled.ArrowUpward,
                    modifier = Modifier.weight(1f)
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(NoraLine))
            Row(verticalAlignment = Alignment.CenterVertically) {
                UsageStatCell(
                    title = "زمان اتصال",
                    value = formatDuration(stats.elapsedMillis),
                    caption = if (stats.active) "زمان همین اتصال" else "آخرین نشست",
                    icon = Icons.Filled.AccessTime,
                    modifier = Modifier.weight(1f)
                )
                Box(Modifier.width(1.dp).height(126.dp).background(NoraLine))
                UsageStatCell(
                    title = "مجموع منتقل‌شده",
                    value = total,
                    caption = "دریافت + ارسال",
                    icon = Icons.Filled.SwapVert,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun UsageStatCell(
    title: String,
    value: String,
    caption: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(NoraAccentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = NoraAccent, modifier = Modifier.size(20.dp))
        }
        Text(title, color = NoraMuted, fontSize = 9.sp, letterSpacing = 0.3.sp, maxLines = 1)
        Text(value, color = NoraInk, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(caption, color = NoraMuted, fontSize = 9.sp, maxLines = 1)
    }
}

private fun formatDuration(elapsedMillis: Long): String {
    val totalSeconds = (elapsedMillis / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

private fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes < 0L) return "—"
    if (bytes < 1_024L) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = -1
    while (value >= 1_024.0 && unitIndex < units.lastIndex) {
        value /= 1_024.0
        unitIndex++
    }
    val pattern = if (value >= 10.0) "%.0f %s" else "%.1f %s"
    return String.format(Locale.US, pattern, value, units[unitIndex])
}

@Composable
private fun ActivityDiagnosticsCard(events: List<String>, onOpenActivity: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, NoraLine),
        colors = CardDefaults.cardColors(containerColor = NoraSurface)
    ) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("عیب‌یابی اتصال", color = NoraInk, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenActivity) { Text("گزارش فعالیت", color = NoraAccent, fontSize = 10.sp) }
            }
            Text("رویدادهای اتصال ثبت می‌شوند؛ تاریخچهٔ مرور وب جمع‌آوری نمی‌شود.", color = NoraMuted, fontSize = 11.sp)
            if (events.isEmpty()) Text("هنوز رویدادی ثبت نشده است.", color = NoraMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            else events.take(2).forEach { Text(it, color = NoraInk, fontSize = 11.sp) }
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
        Text("مرکز اتصال امن", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = NoraAccent, letterSpacing = 1.4.sp)
        Text(title, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, fontSize = 12.sp, color = NoraMuted, lineHeight = 18.sp)
    }
}

@Composable
private fun EmptyProfilesCard(title: String = "هنوز سروری اضافه نکرده‌ای") {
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
            Text(title, fontWeight = FontWeight.Bold, color = NoraInk)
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
    allProfiles: List<ServerProfile>,
    serverGroup: String,
    onGroupChange: (String) -> Unit,
    pingGeneration: Int,
    measuring: Boolean,
    subscriptionSources: List<SubscriptionSource>,
    refreshingSubscriptionIds: Set<String>,
    loadingFreeConfigs: Boolean,
    selectedId: String?,
    onSelect: (ServerProfile) -> Unit,
    onRemove: (Set<String>) -> Unit,
    onEdit: (ServerProfile, ServerProfile) -> Unit,
    onStopPing: () -> Unit,
    onPing: (ServerProfile) -> Unit,
    onPingAll: () -> Unit,
    onOpenImport: () -> Unit,
    onRefreshSubscription: (SubscriptionSource) -> Unit,
    onUpdateSubscription: (SubscriptionSource, String) -> Unit,
    onLoadFreeConfigs: () -> Unit,
    onScan: () -> Unit
) {
    val context = LocalContext.current
    var query by rememberSaveable(serverGroup) { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf("ping") }
    var showGroups by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val selectedSource = remember(subscriptionSources, serverGroup) { subscriptionSources.firstOrNull { it.id == serverGroup } }
    val groupTitle = selectedSource?.title ?: when (serverGroup) {
        MANUAL_SERVERS -> "سرورهای دستی"
        FREE_SERVERS -> "کانفیگ رایگان"
        else -> "همهٔ سرورها"
    }
    LaunchedEffect(pingGeneration) {
        if (pingGeneration > 0) sortMode = "ping"
    }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<SubscriptionSource?>(null) }
    var editedUrl by remember { mutableStateOf("") }
    val filtered = remember(profiles, query) {
        val search = query.trim()
        if (search.isEmpty()) profiles else profiles.filter { it.name.contains(search, ignoreCase = true) }
    }
    var editingProfile by remember { mutableStateOf<ServerProfile?>(null) }
    var advancedProfile by remember { mutableStateOf<ServerProfile?>(null) }
    var sharingProfile by remember { mutableStateOf<ServerProfile?>(null) }
    var confirmFailed by remember(serverGroup, query) { mutableStateOf<Set<String>?>(null) }
    val failed = if (measuring) emptySet() else remember(filtered, ProfileProbeState.latencies) {
        ProfileProbeState.failedIds(filtered)
    }
    val latencies = if (sortMode == "ping") ProfileProbeState.latencies else emptyMap()
    val visibleProfiles = remember(filtered, sortMode, latencies) {
        when (sortMode) {
            "ping" -> filtered.sortedBy { latencies[it.id] ?: Long.MAX_VALUE }
            "name" -> filtered.sortedBy { it.name.lowercase(Locale.ROOT) }
            else -> filtered
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize()
            .preferredFrameRate(if (listState.isScrollInProgress) FrameRateCategory.High else FrameRateCategory.Default),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { BrandHeader() }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("موقعیت‌ها", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk)
                    Text("انتخاب یک موقعیت VPN برای اتصال.", color = NoraMuted, fontSize = 12.sp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onOpenImport, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = NoraAccent)) { Text("افزودن لینک") }
                OutlinedButton(onClick = onScan, modifier = Modifier.weight(1f)) { Text("اسکن QR") }
            }
        }
        item {
            OutlinedButton(
                onClick = { showGroups = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                border = BorderStroke(1.dp, NoraLine),
                shape = RoundedCornerShape(13.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("انتخاب اشتراک", fontSize = 10.sp, color = NoraMuted)
                    Text(groupTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, color = NoraInk)
                }
                Text(profiles.size.toString(), color = NoraMuted)
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
            }
        }
        selectedSource?.let { source ->
            item(key = "subscription-actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val refreshing = source.id in refreshingSubscriptionIds
                    OutlinedButton(
                        onClick = { onRefreshSubscription(source) },
                        enabled = !refreshing,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (refreshing) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("به‌روزرسانی", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { editedUrl = source.url; editingSource = source },
                        enabled = !refreshing,
                        modifier = Modifier.weight(1f)
                    ) { Text("ویرایش لینک", fontSize = 11.sp) }
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("جستجوی کشور یا سرور") },
                shape = RoundedCornerShape(13.dp)
            )
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NoraAccentSoft),
                border = BorderStroke(1.dp, NoraAccent.copy(alpha = 0.18f)),
                shape = RoundedCornerShape(17.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(NoraSurface), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Public, contentDescription = null, tint = NoraAccent)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("کانفیگ رایگان", color = NoraInk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("دریافت و به‌روزرسانی فهرست کانفیگ‌های عمومی نورا", color = NoraMuted, fontSize = 10.sp, lineHeight = 15.sp)
                    }
                    Button(
                        onClick = onLoadFreeConfigs,
                        enabled = !loadingFreeConfigs,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NoraAccent)
                    ) {
                        if (loadingFreeConfigs) CircularProgressIndicator(Modifier.size(17.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("دریافت", fontSize = 11.sp)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = if (measuring) onStopPing else onPingAll,
                    enabled = measuring || profiles.isNotEmpty(),
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(15.dp),
                    border = BorderStroke(1.dp, NoraLine)
                ) {
                    if (measuring) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (measuring) "توقف پینگ" else "پینگ همه", color = NoraInk, fontWeight = FontWeight.Medium, fontSize = 11.sp)
                }
                Box(Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(15.dp),
                        border = BorderStroke(1.dp, NoraLine),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(
                            when (sortMode) {
                                "ping" -> "مرتب‌سازی: کمترین پینگ"
                                "name" -> "مرتب‌سازی: نام"
                                else -> "مرتب‌سازی: پیش‌فرض"
                            },
                            color = NoraInk,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = NoraMuted, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                        listOf(
                            "default" to "مرتب‌سازی: پیش‌فرض",
                            "name" to "مرتب‌سازی: نام",
                            "ping" to "مرتب‌سازی: کمترین پینگ"
                        ).forEach { (mode, label) ->
                            DropdownMenuItem(
                                text = { Text(label, fontSize = 12.sp) },
                                onClick = { sortMode = mode; sortMenuExpanded = false },
                                trailingIcon = {
                                    if (sortMode == mode) Icon(Icons.Filled.Check, contentDescription = null, tint = NoraAccent, modifier = Modifier.size(18.dp))
                                }
                            )
                        }
                    }
                }
            }
        }
        if (failed.isNotEmpty()) {
            item {
                TextButton(onClick = { confirmFailed = failed }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = NoraRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حذف سرورهای بدون پاسخ", color = NoraRed, fontSize = 12.sp)
                    Text("  (${failed.size})", color = NoraRed, fontSize = 12.sp)
                }
            }
        }
        if (profiles.isEmpty()) {
            item { EmptyProfilesCard(if (serverGroup == ALL_SERVERS) "هنوز سروری اضافه نکرده‌ای" else "در این گروه سروری نیست.") }
        } else if (visibleProfiles.isEmpty()) {
            item { SettingsCard("نتیجه‌ای نیست", "عبارت جستجو را تغییر بده.") }
        } else {
            items(visibleProfiles, key = { it.id }) { profile ->
                ProfileRow(
                    profile = profile,
                    selected = profile.id == selectedId,
                    latencyMs = ProfileProbeState.latencies[profile.id],
                    hasPingResult = ProfileProbeState.latencies.containsKey(profile.id),
                    isPinging = profile.id in ProfileProbeState.pendingIds,
                    onClick = { onSelect(profile) },
                    measuring = measuring,
                    onEdit = { editingProfile = profile },
                    onShare = { sharingProfile = profile },
                    onRemove = { onRemove(setOf(profile.id)) },
                    onPing = { onPing(profile) }
                )
            }
        }
    }
    confirmFailed?.let { candidates ->
        val ids = candidates.intersect(failed)
        AlertDialog(
            onDismissRequest = { confirmFailed = null },
            title = { Text("حذف سرورهای بدون پاسخ", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DetailRow("تعداد سرورها", ids.size.toString())
                    Text("فقط سرورهای آزمایش‌شدهٔ این فهرست حذف می‌شوند. اگر اینترنت قطع بود، دوباره پینگ بگیر.", fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = ids.isNotEmpty() && !measuring, onClick = {
                    onRemove(ids)
                    confirmFailed = null
                }) { Text("حذف", color = NoraRed) }
            },
            dismissButton = { TextButton(onClick = { confirmFailed = null }) { Text("انصراف") } },
            containerColor = NoraSurface
        )
    }
    editingProfile?.let { original ->
        ProfileParameterEditor(
            profile = original,
            onSave = onEdit,
            onDelete = { onRemove(setOf(original.id)) },
            onAdvanced = { advancedProfile = original; editingProfile = null },
            onDismiss = { editingProfile = null }
        )
    }
    advancedProfile?.let { original ->
        EditProfileDialog(original, onEdit) { advancedProfile = null }
    }
    sharingProfile?.let { profile ->
        ProfileShareDialog(profile) { sharingProfile = null }
    }
    if (showGroups) {
        SubscriptionPicker(
            sources = subscriptionSources,
            profiles = allProfiles,
            selectedGroup = serverGroup,
            onDismiss = { showGroups = false },
            onChoose = {
                onGroupChange(it)
                showGroups = false
                listState.requestScrollToItem(0)
            }
        )
    }
    editingSource?.let { source ->
        AlertDialog(
            onDismissRequest = { editingSource = null },
            title = { Text("ویرایش لینک اشتراک", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("نشانی جدید پس از دریافت موفق جایگزین می‌شود.", color = NoraMuted, fontSize = 12.sp)
                    OutlinedTextField(
                        value = editedUrl,
                        onValueChange = { editedUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 4,
                        label = { Text("لینک اشتراک HTTPS") },
                        shape = RoundedCornerShape(13.dp)
                    )
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (pasted.isNotBlank()) editedUrl = pasted.trim()
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        border = BorderStroke(1.dp, NoraLine)
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = NoraAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("چسباندن از کلیپ‌بورد", color = NoraInk)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onUpdateSubscription(source, editedUrl); editingSource = null },
                    enabled = editedUrl.trim().startsWith("https://", ignoreCase = true),
                    colors = ButtonDefaults.buttonColors(containerColor = NoraAccent)
                ) { Text("ذخیره و دریافت") }
            },
            dismissButton = { TextButton(onClick = { editingSource = null }) { Text("انصراف") } },
            containerColor = NoraSurface,
            shape = RoundedCornerShape(22.dp)
        )
    }
}

@Composable
private fun SubscriptionPicker(
    sources: List<SubscriptionSource>,
    profiles: List<ServerProfile>,
    selectedGroup: String,
    onDismiss: () -> Unit,
    onChoose: (String) -> Unit
) {
    val groups = remember(sources) {
        listOf(
            ALL_SERVERS to "همهٔ سرورها",
            MANUAL_SERVERS to "سرورهای دستی",
            FREE_SERVERS to "کانفیگ رایگان"
        ) + sources.mapIndexed { index, source -> source.id to "${index + 1}. ${source.title}" }
    }
    val counts = remember(profiles) { profiles.groupingBy { it.subscriptionId }.eachCount() }
    val freeCount = remember(counts) {
        counts.entries.sumOf { (id, count) -> if (id?.startsWith("free:") == true) count else 0 }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("انتخاب اشتراک", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                items(groups, key = { it.first }) { (id, label) ->
                    val selected = id == selectedGroup
                    val count = when (id) {
                        ALL_SERVERS -> profiles.size
                        MANUAL_SERVERS -> counts[null] ?: 0
                        FREE_SERVERS -> freeCount
                        else -> counts[id] ?: 0
                    }
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) NoraAccentSoft else Color.Transparent)
                            .clickable(onClick = { onChoose(id) })
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(label, Modifier.weight(1f), color = NoraInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(count.toString(), color = NoraMuted, fontSize = 12.sp)
                        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = NoraAccent, modifier = Modifier.size(16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
        containerColor = NoraSurface
    )
}

@Composable
private fun ProfileRow(
    profile: ServerProfile,
    selected: Boolean,
    latencyMs: Long?,
    hasPingResult: Boolean,
    isPinging: Boolean,
    onClick: () -> Unit,
    measuring: Boolean,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
    onPing: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val protocol = remember(profile.outboundJson) { profileProtocol(profile) ?: "Xray" }
    val core = remember(profile.outboundJson) { ProfileCore.forOutbound(org.json.JSONObject(profile.outboundJson)) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (selected) NoraAccentSoft else NoraSurface),
        border = BorderStroke(1.dp, if (selected) NoraAccent.copy(alpha = 0.6f) else NoraLine),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(NoraSurfaceRaised), contentAlignment = Alignment.Center) {
                Text(remember(profile.name) { countryFlag(profile.name) }, fontSize = 20.sp)
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.name, color = NoraInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(protocol, color = NoraAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (core != ProfileCore.XRAY) Text(core.label, color = NoraMuted, fontSize = 10.sp)
                    if (selected) Text("انتخاب‌شده", color = NoraMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                when {
                    isPinging -> "…"
                    latencyMs != null -> "$latencyMs ms"
                    hasPingResult -> "بدون پاسخ"
                    else -> "– ms"
                },
                color = NoraMuted,
                fontSize = 9.sp
            )
            IconButton(onClick = onPing, enabled = !measuring) {
                if (isPinging) CircularProgressIndicator(Modifier.size(15.dp), color = NoraAccent, strokeWidth = 2.dp)
                else Icon(Icons.Filled.MonitorHeart, contentDescription = tr("پینگ سرور"), tint = NoraAccent, modifier = Modifier.size(19.dp))
            }
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = tr("عملیات سرور"), tint = NoraMuted)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text("اشتراک‌گذاری کانفیگ", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Filled.Share, null) },
                        onClick = { expanded = false; onShare() }
                    )
                    DropdownMenuItem(
                        text = { Text("ویرایش کانفیگ", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                        enabled = !measuring,
                        onClick = { expanded = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text("حذف", color = NoraRed, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = NoraRed) },
                        enabled = !measuring,
                        onClick = { expanded = false; onRemove() }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditProfileDialog(
    profile: ServerProfile,
    onEdit: (ServerProfile, ServerProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(profile) { mutableStateOf(profile.name) }
    var original by remember(profile) { mutableStateOf("") }
    var input by remember(profile) { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(profile) {
        original = withContext(Dispatchers.Default) { ProfileImporter.singleConfig(profile) }
        input = original
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("ویرایش کانفیگ", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), enabled = !saving,
                    label = { Text("نام سرور") }
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = input, onValueChange = { input = it; error = null },
                        enabled = !saving && original.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6,
                        label = { Text(profileLabel("لینک، JSON یا YAML کانفیگ", "Profile link, JSON or YAML")) }, isError = error != null
                    )
                }
                error?.let { Text(it, color = NoraRed, fontSize = 12.sp) }
                if (profile.subscriptionId != null) {
                    Text("به‌روزرسانی اشتراک ممکن است ویرایش محلی را جایگزین کند.", color = NoraMuted, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && input.isNotBlank() && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        try {
                            val updated = withContext(Dispatchers.Default) {
                                runCatching { ProfileImporter.edit(profile, name, input, original) }.getOrNull()
                            }
                            if (updated == null) error = profileLabel("یک لینک تکی، JSON یا YAML سازگار وارد کن.", "Enter a compatible single link, JSON or YAML profile.")
                            else {
                                onEdit(profile, updated)
                                onDismiss()
                            }
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            error = "تغییرات ذخیره نشد. دوباره تلاش کن."
                        } finally {
                            saving = false
                        }
                    }
                }
            ) { Text("ذخیره") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("انصراف") } },
        containerColor = NoraSurface
    )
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAppPicker by remember { mutableStateOf(false) }
    var loadingInstalledApps by remember { mutableStateOf(false) }
    var installedAppsLoaded by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var appSearch by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf(NoraPreferences.socksPort.toString()) }
    var muxConcurrencyText by remember { mutableStateOf(NoraPreferences.muxConcurrency.toString()) }
    var fragmentLengthText by remember { mutableStateOf(NoraPreferences.fragmentLength) }
    var fragmentDelayText by remember { mutableStateOf(NoraPreferences.fragmentDelay) }
    var accentMenuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LazyColumn(
        modifier = modifier.fillMaxSize()
            .preferredFrameRate(if (listState.isScrollInProgress) FrameRateCategory.High else FrameRateCategory.Default),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        item { BrandHeader() }
        item {
            Column {
                Text("تنظیمات", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = NoraInk)
                Text("تغییرات شبکه برای اتصال بعدی اعمال می‌شوند.", color = NoraMuted, fontSize = 12.sp)
            }
        }
        item {
            SettingsGroup(title = "ظاهر", subtitle = "نمای روشن یا تاریک را انتخاب کن.") {
                PreferenceSwitchRow(
                    title = "تم تاریک",
                    description = "پوستهٔ روشن/تاریک نورا",
                    checked = NoraPreferences.darkTheme,
                    onCheckedChange = { NoraPreferences.setDarkTheme(context, it) }
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(NoraLine))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("زبان رابط", color = NoraInk, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        Text("فارسی یا انگلیسی", color = NoraMuted, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = {
                        NoraPreferences.setLanguage(context, if (NoraPreferences.language == "fa") "en" else "fa")
                    }, border = BorderStroke(1.dp, NoraLine), shape = RoundedCornerShape(10.dp)) {
                        Text(if (NoraPreferences.language == "fa") "English" else "فارسی", color = NoraAccent)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("رنگ تأکیدی", color = NoraAccent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("برای دکمه‌ها، برجسته‌سازی و کنترل‌های فعال رنگ انتخاب کن.", color = NoraMuted, fontSize = 10.sp)
                }
                Box {
                    OutlinedButton(
                        onClick = { accentMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, if (accentMenuExpanded) NoraAccent else NoraLine),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            NoraAccentOptions.firstOrNull { it.key == NoraPreferences.accent }?.label ?: "نارنجی",
                            color = NoraInk,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start
                        )
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (accentMenuExpanded) NoraAccent else NoraMuted
                        )
                    }
                    DropdownMenu(expanded = accentMenuExpanded, onDismissRequest = { accentMenuExpanded = false }) {
                        NoraAccentOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label, color = if (NoraPreferences.accent == option.key) NoraAccent else NoraInk) },
                                onClick = {
                                    NoraPreferences.setAccent(context, option.key)
                                    accentMenuExpanded = false
                                },
                                leadingIcon = {
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(option.color))
                                },
                                trailingIcon = {
                                    if (NoraPreferences.accent == option.key) Icon(Icons.Filled.Check, contentDescription = null, tint = NoraAccent, modifier = Modifier.size(18.dp))
                                }
                            )
                        }
                    }
                }
                NoraAccentOptions.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { option ->
                            Card(
                                modifier = Modifier.weight(1f).height(70.dp).clickable { NoraPreferences.setAccent(context, option.key) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    if (NoraPreferences.accent == option.key) 2.dp else 1.dp,
                                    if (NoraPreferences.accent == option.key) option.color else NoraLine
                                ),
                                colors = CardDefaults.cardColors(containerColor = if (NoraPreferences.accent == option.key) NoraAccentSoft else NoraSurface)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(Modifier.size(22.dp).clip(CircleShape).background(option.color))
                                    Spacer(Modifier.height(5.dp))
                                    Text(option.label, color = NoraInk, fontSize = 8.sp, maxLines = 1)
                                }
                            }
                        }
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            SettingsGroup(title = "اتصال", subtitle = "روش اتصال و پراکسی محلی.") {
                PreferenceSwitchRow(
                    title = "حالت فقط پراکسی",
                    description = "SOCKS5 محلی را باز می‌کند و مسیرهای سیستم را تغییر نمی‌دهد.",
                    checked = NoraPreferences.proxyOnly,
                    onCheckedChange = { NoraPreferences.setProxyOnly(context, it) }
                )
                if (NoraPreferences.proxyOnly) {
                    Text("نشانی پراکسی فقط روی همین دستگاه در دسترس است: 127.0.0.1", color = NoraMuted, fontSize = 11.sp)
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { value ->
                            portText = value.filter(Char::isDigit).take(5)
                            portText.toIntOrNull()?.takeIf { it in 1024..65535 }?.let { NoraPreferences.setSocksPort(context, it) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("درگاه SOCKS5") },
                        shape = RoundedCornerShape(12.dp)
                    )
                    Text("درگاه پیش‌فرض: 10808 · پس از تغییر، اتصال را دوباره برقرار کن.", color = NoraMuted, fontSize = 10.sp)
                }
            }
        }
        item {
            SettingsGroup(title = "MUX", subtitle = "چند درخواست را روی یک اتصال پروکسی عبور بده.") {
                PreferenceSwitchRow(
                    title = "فعال‌کردن MUX",
                    description = "تعداد اتصال‌های هم‌زمان را برای اتصال بعدی تنظیم کن.",
                    checked = NoraPreferences.muxEnabled,
                    onCheckedChange = { NoraPreferences.setMuxEnabled(context, it) }
                )
                if (NoraPreferences.muxEnabled) {
                    OutlinedTextField(
                        value = muxConcurrencyText,
                        onValueChange = { value ->
                            muxConcurrencyText = value.filter(Char::isDigit).take(2)
                            muxConcurrencyText.toIntOrNull()?.takeIf { it in 1..64 }?.let { NoraPreferences.setMuxConcurrency(context, it) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("تعداد اتصال‌های هم‌زمان") },
                        supportingText = { Text("از ۱ تا ۶۴ · مقدار پیشنهادی ۸") },
                        shape = RoundedCornerShape(12.dp)
                    )
                    Text("MUX روی gRPC، XHTTP و VLESS Vision اعمال نمی‌شود تا از چندلایه‌شدن اتصال جلوگیری شود.", color = NoraMuted, fontSize = 10.sp)
                }
            }
        }
        item {
            SettingsGroup(title = "قطعه‌سازی", subtitle = "تقسیم بسته‌های شروع اتصال TLS؛ برای بعضی شبکه‌ها کاربرد دارد.") {
                PreferenceSwitchRow(
                    title = "فعال‌کردن Fragment",
                    description = "این گزینه در شروع اتصال بعدی روی کانفیگ‌های پشتیبانی‌شده اعمال می‌شود.",
                    checked = NoraPreferences.fragmentEnabled,
                    onCheckedChange = { NoraPreferences.setFragmentEnabled(context, it) }
                )
                if (NoraPreferences.fragmentEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { NoraPreferences.setFragmentPackets(context, "tlshello") },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, if (NoraPreferences.fragmentPackets == "tlshello") NoraAccent else NoraLine)
                        ) { Text("TLS hello", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = { NoraPreferences.setFragmentPackets(context, "1-3") },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, if (NoraPreferences.fragmentPackets == "1-3") NoraAccent else NoraLine)
                        ) { Text("بسته‌های ۱ تا ۳", fontSize = 11.sp) }
                    }
                    OutlinedTextField(
                        value = fragmentLengthText,
                        onValueChange = { value ->
                            fragmentLengthText = value.filter { it.isDigit() || it == '-' }.take(11)
                            NoraPreferences.setFragmentLength(context, fragmentLengthText)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("اندازهٔ قطعه‌ها (بایت)") },
                        placeholder = { Text("50-100") },
                        supportingText = { Text("فرمت بازه، مثل 50-100") },
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = fragmentDelayText,
                        onValueChange = { value ->
                            fragmentDelayText = value.filter { it.isDigit() || it == '-' }.take(9)
                            NoraPreferences.setFragmentDelay(context, fragmentDelayText)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("فاصلهٔ قطعه‌ها (میلی‌ثانیه)") },
                        placeholder = { Text("10-20") },
                        supportingText = { Text("فرمت بازه، مثل 10-20") },
                        shape = RoundedCornerShape(12.dp)
                    )
                    Text("Fragment فقط روی پروفایل TLSدار اعمال می‌شود؛ در Reality حالت TLS hello به 1-3 تبدیل می‌شود.", color = NoraMuted, fontSize = 10.sp, lineHeight = 15.sp)
                }
            }
        }
        item {
            SettingsGroup(
                title = profileLabel("مسیر مستقیم کشورها", "Direct country routing"),
                subtitle = profileLabel(
                    "دامنه‌ها و IPهای داخلی کشور انتخابی از اتصال مستقیم استفاده می‌کنند. تغییر از اتصال بعدی اعمال می‌شود.",
                    "Matching domains and IPs use a direct connection. Changes apply on the next connection."
                )
            ) {
                DirectCountry.entries.forEach { country ->
                    PreferenceSwitchRow(
                        title = profileLabel(country.fa, country.en),
                        description = "GeoSite + GeoIP",
                        checked = country.code in NoraPreferences.directCountries,
                        onCheckedChange = { NoraPreferences.setDirectCountry(context, country, it) }
                    )
                }
            }
        }
        item {
            SettingsGroup(title = "تونل‌سازی برنامه‌ها", subtitle = "انتخاب کن کدام برنامه‌ها از VPN استفاده کنند.") {
                PreferenceSwitchRow(
                    title = "فعال‌کردن split tunneling",
                    description = if (NoraPreferences.proxyOnly) "در حالت پراکسی، مسیر سیستم تغییر نمی‌کند." else "برنامه‌های انتخابی را از مسیر VPN عبور بده.",
                    checked = NoraPreferences.splitMode != "all",
                    enabled = !NoraPreferences.proxyOnly,
                    onCheckedChange = { enabled ->
                        NoraPreferences.setSplitMode(context, if (!enabled) "all" else "exclude")
                    }
                )
                if (NoraPreferences.splitMode != "all") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { NoraPreferences.setSplitMode(context, "exclude") },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, if (NoraPreferences.splitMode == "exclude") NoraAccent else NoraLine)
                        ) { Text("همه به‌جز انتخابی", fontSize = 10.sp) }
                        OutlinedButton(
                            onClick = { NoraPreferences.setSplitMode(context, "include") },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, if (NoraPreferences.splitMode == "include") NoraAccent else NoraLine)
                        ) { Text("فقط انتخابی‌ها", fontSize = 10.sp) }
                    }
                    Text(
                        if (NoraPreferences.splitMode == "include") "فقط برنامه‌های انتخاب‌شده از VPN استفاده می‌کنند." else "برنامه‌های انتخاب‌شده از VPN خارج می‌مانند.",
                        color = NoraMuted,
                        fontSize = 10.sp
                    )
                    OutlinedButton(
                        onClick = {
                            appSearch = ""
                            showAppPicker = true
                            if (!installedAppsLoaded && !loadingInstalledApps) {
                                loadingInstalledApps = true
                                scope.launch {
                                    try {
                                        installedApps = withContext(Dispatchers.IO) {
                                            runCatching { loadLaunchableApps(context) }.getOrDefault(emptyList())
                                        }
                                    } finally {
                                        installedAppsLoaded = true
                                        loadingInstalledApps = false
                                    }
                                }
                            }
                        },
                        enabled = !NoraPreferences.proxyOnly,
                        border = BorderStroke(1.dp, NoraLine)
                    ) { Text("انتخاب برنامه‌ها · ${NoraPreferences.splitPackages.size}") }
                }
            }
        }
        item {
            SettingsCard(title = "حریم خصوصی", body = "پروفایل‌ها به‌صورت رمزگذاری‌شده روی دستگاه ذخیره می‌شوند. نام برنامه‌ها فقط برای تنظیم split tunneling خوانده می‌شود.")
        }
        item {
            SettingsGroup(
                title = "دربارهٔ Nora VPN",
                subtitle = "Nora VPN یک کلاینت Xray است و سرور یا اشتراک اینترنتی ارائه نمی‌کند. برای اتصال، کانفیگ سرور خودت را وارد کن."
            ) {
                Text("لطفاً برای دریافت آپدیت‌های بعدی به کانال تلگرام ما بپیوندید.", color = NoraInk, fontSize = 13.sp)
                Button(
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/myandroidplus")))
                        } catch (_: android.content.ActivityNotFoundException) {
                            Toast.makeText(context, tr("برنامه‌ای برای باز کردن لینک پیدا نشد."), Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("عضویت در کانال تلگرام", fontWeight = FontWeight.Bold) }
            }
        }
        item { PrivacyNote() }
    }

    if (showAppPicker) {
        // Keep saved entries removable even if an app was uninstalled or hidden.
        val choices = remember(installedApps, NoraPreferences.splitPackages) {
            val installed = installedApps.mapTo(hashSetOf()) { it.packageName }
            val missing = (NoraPreferences.splitPackages - installed).map { InstalledApp(it, it) }
            missing + installedApps
        }
        val visibleApps = remember(choices, appSearch) {
            choices.filter { it.label.contains(appSearch, ignoreCase = true) || it.packageName.contains(appSearch, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("انتخاب برنامه‌ها", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = appSearch,
                        onValueChange = { appSearch = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("جستجوی برنامه") }
                    )
                    Text("انتخاب‌ها به‌صورت خودکار ذخیره می‌شوند.", color = NoraMuted, fontSize = 11.sp)
                    when {
                        loadingInstalledApps -> Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = NoraAccent, strokeWidth = 2.dp)
                        }
                        visibleApps.isEmpty() -> Text("برنامه‌ای پیدا نشد.", color = NoraMuted, fontSize = 12.sp)
                        else -> LazyColumn(Modifier.height(340.dp)) {
                            items(visibleApps, key = { it.packageName }) { app ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().toggleable(
                                        value = app.packageName in NoraPreferences.splitPackages,
                                        role = androidx.compose.ui.semantics.Role.Checkbox,
                                        onValueChange = { NoraPreferences.toggleSplitPackage(context, app.packageName) }
                                    ).padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = app.packageName in NoraPreferences.splitPackages, onCheckedChange = null)
                                    Column {
                                        Text(app.label, color = NoraInk, fontSize = 13.sp)
                                        Text(app.packageName, color = NoraMuted, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showAppPicker = false }) { Text("تمام") }
            },
            containerColor = NoraSurface
        )
    }
}

private data class InstalledApp(val label: String, val packageName: String)

@Suppress("DEPRECATION")
private fun loadLaunchableApps(context: Context): List<InstalledApp> {
    val packageManager = context.packageManager
    return packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        .filter { it.packageName != context.packageName && packageManager.getLaunchIntentForPackage(it.packageName) != null }
        .map { InstalledApp(packageManager.getApplicationLabel(it).toString(), it.packageName) }
        .sortedBy { it.label.lowercase() }
}

private fun subscriptionTitle(address: String): String =
    runCatching { URL(address).host.take(80) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: "اشتراک"

@Composable
private fun SettingsGroup(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NoraSurface),
        border = BorderStroke(1.dp, NoraLine),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = NoraInk)
            Text(subtitle, fontSize = 11.sp, color = NoraMuted)
            content()
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = NoraInk, fontWeight = FontWeight.Medium, fontSize = 13.sp)
            Text(description, color = NoraMuted, fontSize = 10.sp, lineHeight = 15.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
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
