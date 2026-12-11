package com.jnuspro.kasir.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.jnuspro.kasir.util.Branding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.jnuspro.kasir.data.repo.AppSettings
import com.jnuspro.kasir.license.LicenseState
import com.jnuspro.kasir.ui.components.Pill
import com.jnuspro.kasir.ui.screens.DashboardScreen
import com.jnuspro.kasir.ui.screens.ExpensesScreen
import com.jnuspro.kasir.ui.screens.HistoryScreen
import com.jnuspro.kasir.ui.screens.HppScreen
import com.jnuspro.kasir.ui.screens.IngredientsScreen
import com.jnuspro.kasir.ui.screens.MenuScreen
import com.jnuspro.kasir.ui.screens.NotificationsDialog
import com.jnuspro.kasir.ui.screens.PosScreen
import com.jnuspro.kasir.ui.screens.ReportsScreen
import com.jnuspro.kasir.ui.screens.SettingsScreen
import com.jnuspro.kasir.ui.screens.rememberAlerts
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Espresso
import com.jnuspro.kasir.ui.theme.Warning
import kotlinx.coroutines.launch

enum class Dest(val title: String, val group: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", "Utama", Icons.Default.Dashboard),
    POS("Kasir", "Kasir & Pesanan", Icons.Default.PointOfSale),
    HISTORY("Riwayat Transaksi", "Kasir & Pesanan", Icons.AutoMirrored.Filled.ReceiptLong),
    MENU("Master Menu", "Menu & Resep", Icons.Default.RestaurantMenu),
    HPP("Resep & HPP Menu", "Menu & Resep", Icons.Default.Calculate),
    INGREDIENTS("Bahan Baku & Stok", "Menu & Resep", Icons.Default.Inventory2),
    EXPENSES("Kas & Pengeluaran", "Keuangan", Icons.Default.Wallet),
    REPORTS("Laporan", "Keuangan", Icons.Default.Assessment),
    SETTINGS("Pengaturan & Lisensi", "Pengaturan", Icons.Default.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KasirRoot() {
    val c = container()
    var dest by remember { mutableStateOf(Dest.DASHBOARD) }
    val settings by c.settings.settings.collectAsState(initial = AppSettings())
    val license by c.license.state.collectAsState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val wide = LocalConfiguration.current.screenWidthDp >= 900
    var showBell by remember { mutableStateOf(false) }
    val alerts = rememberAlerts()

    val brandVer by c.branding.version.collectAsState()
    val background = remember(brandVer) { c.branding.load(Branding.Kind.BACKGROUND)?.asImageBitmap() }
    val logo = remember(brandVer) { c.branding.load(Branding.Kind.LOGO, 200)?.asImageBitmap() }
    var weeklyNote by remember { mutableStateOf<String?>(null) }
    var askHome by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(Unit) {
        c.license.refresh(c.sales.demoSalesCount())
        if (c.settings.getRaw("homeShortcutAsked") == null && com.jnuspro.kasir.util.HomeShortcut.supported(ctx)) {
            c.settings.putRaw("homeShortcutAsked", "1"); askHome = true
        }
        runCatching { c.exporter.weeklyIfDue() }.getOrNull()?.let { weeklyNote = "Laporan Excel minggu lalu tersimpan di ${it.location}" }
    }

    val drawer: @Composable () -> Unit = {
        DrawerContent(dest, settings.businessName, logo) { d -> dest = d; scope.launch { drawerState.close() } }
    }

    val content: @Composable () -> Unit = {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(dest.title, style = MaterialTheme.typography.titleMedium)
                            Text(settings.businessName, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                        }
                    },
                    navigationIcon = {
                        if (!wide) IconButton(onClick = { scope.launch { drawerState.open() } }) { Icon(Icons.Default.Menu, "Menu") }
                    },
                    actions = {
                        LicenseBadge(license) { dest = Dest.SETTINGS }
                        IconButton(onClick = { showBell = true }) {
                            BadgedBox(badge = { if (alerts.isNotEmpty()) Badge(containerColor = Chili) { Text(alerts.size.toString()) } }) {
                                Icon(Icons.Default.Notifications, "Notifikasi")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Espresso, titleContentColor = Color.White,
                        navigationIconContentColor = Color.White, actionIconContentColor = Color.White,
                    ),
                )
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                if (background != null) {
                    Image(background, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.86f)))
                }
                when (dest) {
                    Dest.DASHBOARD -> DashboardScreen(onNavigate = { dest = it })
                    Dest.POS -> PosScreen()
                    Dest.HISTORY -> HistoryScreen()
                    Dest.MENU -> MenuScreen()
                    Dest.HPP -> HppScreen()
                    Dest.INGREDIENTS -> IngredientsScreen()
                    Dest.EXPENSES -> ExpensesScreen()
                    Dest.REPORTS -> ReportsScreen()
                    Dest.SETTINGS -> SettingsScreen()
                }
            }
        }
    }

    if (wide) {
        PermanentNavigationDrawer(drawerContent = { PermanentDrawerSheet(Modifier.width(260.dp), drawerContainerColor = Espresso) { drawer() } }) { content() }
    } else {
        ModalNavigationDrawer(drawerState = drawerState, drawerContent = { ModalDrawerSheet(drawerContainerColor = Espresso) { drawer() } }) { content() }
    }
    if (askHome) AlertDialog(
        onDismissRequest = { askHome = false },
        title = { Text("Tambahkan ikon ke layar utama?") },
        text = { Text("Supaya Kasir Nusantara mudah dibuka, tambahkan ikonnya di layar utama HP. Setelah ini akan muncul pertanyaan dari HP, tekan \"Tambah\".") },
        confirmButton = { TextButton({ com.jnuspro.kasir.util.HomeShortcut.request(ctx); askHome = false }) { Text("Tambahkan") } },
        dismissButton = { TextButton({ askHome = false }) { Text("Nanti saja") } },
    )
    weeklyNote?.let { AlertDialog(onDismissRequest = { weeklyNote = null }, title = { Text("Ekspor mingguan") }, text = { Text(it) }, confirmButton = { TextButton({ weeklyNote = null }) { Text("OK") } }) }
    if (showBell) NotificationsDialog(alerts, onDismiss = { showBell = false }, onOpen = { dest = it; showBell = false })
}

@Composable
private fun LicenseBadge(state: LicenseState, onClick: () -> Unit) {
    when (state) {
        is LicenseState.Active -> {}
        is LicenseState.Demo -> Box(Modifier.padding(end = 4.dp)) { Pill("DEMO ${state.daysLeft} hari", Warning) }
        LicenseState.DemoExpired -> Pill("DEMO HABIS", Chili)
        LicenseState.ClockTampered -> Pill("JAM HP SALAH", Chili)
    }
}

@Composable
private fun DrawerContent(current: Dest, businessName: String, logo: ImageBitmap?, onSelect: (Dest) -> Unit) {
    Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (logo != null) Image(logo, "Logo", Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color.White), contentScale = ContentScale.Fit)
            else Box(Modifier.width(6.dp).height(28.dp).background(Chili))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Kasir Nusantara", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(businessName, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
            }
        }
        var lastGroup = ""
        Dest.entries.forEach { d ->
            if (d.group != lastGroup) {
                lastGroup = d.group
                Text(d.group.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp))
            }
            NavigationDrawerItem(
                label = { Text(d.title) }, icon = { Icon(d.icon, null) }, selected = d == current, onClick = { onSelect(d) },
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = Chili, unselectedContainerColor = Color.Transparent,
                    selectedTextColor = Color.White, unselectedTextColor = Color.White.copy(alpha = 0.85f),
                    selectedIconColor = Color.White, unselectedIconColor = Color.White.copy(alpha = 0.7f),
                ),
            )
        }
    }
}
