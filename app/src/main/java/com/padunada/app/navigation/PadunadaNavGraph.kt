package com.padunada.app.navigation

import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.material3.CircularProgressIndicator
import android.net.Uri
import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.padunada.app.ui.components.PadunadaIntro
import com.padunada.app.ui.components.animationsDisabled
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.padunada.app.model.UserRole
import com.padunada.app.ui.screens.account.AccountInfoDoc
import com.padunada.app.ui.screens.account.AccountInfoScreen
import com.padunada.app.ui.screens.account.DemoAccountScreen
import com.padunada.app.ui.screens.account.LoginScreen
import com.padunada.app.ui.screens.admin.AdminHandleReportScreen
import com.padunada.app.ui.screens.admin.AdminPaymentDetailScreen
import com.padunada.app.ui.screens.admin.AdminPaymentsScreen
import com.padunada.app.ui.screens.admin.AdminTask
import com.padunada.app.ui.screens.admin.AdminInboxScreen
import com.padunada.app.ui.screens.admin.AdminManageConcertsScreen
import com.padunada.app.ui.screens.admin.AdminValidateScheduleScreen
import com.padunada.app.ui.screens.audience.BandDirectoryScreen
import com.padunada.app.ui.screens.audience.BandProfileScreen
import com.padunada.app.ui.screens.audience.BuyerReportDetailScreen
import com.padunada.app.ui.screens.audience.ConcertDetailScreen
import com.padunada.app.ui.screens.audience.ETicketDetailScreen
import com.padunada.app.ui.screens.audience.ExploreScreen
import com.padunada.app.ui.screens.audience.FilterConcertsScreen
import com.padunada.app.ui.screens.audience.MyTicketsScreen
import com.padunada.app.ui.screens.audience.OrderConfirmationScreen
import com.padunada.app.ui.screens.audience.OrderSummaryScreen
import com.padunada.app.ui.screens.audience.ReportIssueScreen
import com.padunada.app.ui.screens.audience.SearchResultsScreen
import com.padunada.app.ui.screens.audience.SelectTicketScreen
import com.padunada.app.ui.screens.audience.SelectVipSeatScreen
import com.padunada.app.ui.screens.audience.Venue3DScreen
import com.padunada.app.ui.screens.audience.VenueLocationScreen
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel

object PadunadaRoutes {
    const val LOGIN = "login"
    const val EXPLORE = "explore"
    const val SEARCH = "search"
    const val FILTER = "filter"
    const val BANDS = "bands"
    const val BAND_PROFILE = "band/{bandId}"
    const val CONCERT_DETAIL = "concert/{concertId}"
    const val VENUE_LOCATION = "venue/{concertId}"
    const val SELECT_TICKET = "select-ticket/{concertId}?categoryId={categoryId}"
    const val SELECT_VIP_SEATS = "select-seats/{concertId}/{categoryId}?seatId={seatId}"
    const val VENUE_3D = "venue-3d/{concertId}?categoryId={categoryId}&seatId={seatId}&pov={pov}"
    const val ORDER_SUMMARY = "order-summary"
    const val ORDER_CONFIRMATION = "order-confirmation/{orderCode}"
    const val MY_TICKETS = "my-tickets"
    const val E_TICKET_DETAIL = "e-ticket/{orderCode}"
    const val REPORT_ISSUE = "report-issue/{orderCode}"
    const val BUYER_REPORT_DETAIL = "buyer-report/{reportId}"
    const val DEMO_ACCOUNT = "demo-account"
    const val ACCOUNT_INFO = "account-info/{doc}"
    const val ADMIN_INBOX = "admin-inbox"
    const val ADMIN_HANDLE_REPORT = "admin-handle-report/{reportId}"
    const val ADMIN_MANAGE_CONCERTS = "admin-manage-concerts"
    const val ADMIN_VALIDATE_SCHEDULE = "admin-validate-schedule?concertId={concertId}"
    const val ADMIN_PAYMENTS = "admin-payments"
    const val ADMIN_PAYMENT_DETAIL = "admin-payment/{orderCode}"

    fun bandProfile(bandId: String) = "band/${Uri.encode(bandId)}"
    fun concertDetail(concertId: String) = "concert/${Uri.encode(concertId)}"
    fun venueLocation(concertId: String) = "venue/${Uri.encode(concertId)}"
    fun selectTicket(concertId: String, categoryId: String? = null) =
        if (categoryId.isNullOrBlank()) "select-ticket/${Uri.encode(concertId)}"
        else "select-ticket/${Uri.encode(concertId)}?categoryId=${Uri.encode(categoryId)}"
    fun selectVipSeats(concertId: String, categoryId: String, seatId: String? = null) =
        "select-seats/${Uri.encode(concertId)}/${Uri.encode(categoryId)}" +
            if (seatId.isNullOrBlank()) "" else "?seatId=${Uri.encode(seatId)}"
    fun venue3d(concertId: String, categoryId: String? = null, seatId: String? = null, pov: Boolean = false): String {
        val params = buildList {
            if (!categoryId.isNullOrBlank()) add("categoryId=${Uri.encode(categoryId)}")
            if (!seatId.isNullOrBlank()) add("seatId=${Uri.encode(seatId)}")
            if (pov) add("pov=true")
        }
        return "venue-3d/${Uri.encode(concertId)}" + if (params.isEmpty()) "" else "?" + params.joinToString("&")
    }
    fun orderConfirmation(orderCode: String) = "order-confirmation/${Uri.encode(orderCode)}"
    fun eTicketDetail(orderCode: String) = "e-ticket/${Uri.encode(orderCode)}"
    fun reportIssue(orderCode: String) = "report-issue/${Uri.encode(orderCode)}"
    fun accountInfo(doc: String) = "account-info/${Uri.encode(doc)}"
    fun buyerReportDetail(reportId: String) = "buyer-report/${Uri.encode(reportId)}"
    fun adminHandleReport(reportId: String) = "admin-handle-report/${Uri.encode(reportId)}"
    fun adminPaymentDetail(orderCode: String) = "admin-payment/${Uri.encode(orderCode)}"
    fun adminValidateSchedule(concertId: String? = null) =
        if (concertId.isNullOrBlank()) "admin-validate-schedule"
        else "admin-validate-schedule?concertId=${Uri.encode(concertId)}"
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun PadunadaAppNavHost(
    viewModel: PadunadaViewModel = viewModel(factory = PadunadaViewModel.Factory)
) {
    val ready by viewModel.ready.collectAsState()
    val context = LocalContext.current
    // Animasi pembuka diputar sekali tiap aplikasi dibuka (tidak diulang saat layar diputar),
    // dan dilewati bila animasi sistem dimatikan.
    var introDone by rememberSaveable { mutableStateOf(animationsDisabled(context)) }
    val reveal = remember { Animatable(if (introDone) 1f else 0f) }
    val scope = rememberCoroutineScope()
    // Latar jendela (teal + logo dari tema pembuka) diganti krem setelah animasi selesai, supaya
    // celah saat keyboard muncul atau layar berganti tidak memperlihatkan logo.
    val view = LocalView.current
    LaunchedEffect(introDone) {
        if (introDone) (view.context as? Activity)?.window?.setBackgroundDrawable(ColorDrawable(CreamBackground.toArgb()))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (ready) {
            // Aplikasi muncul dari balik animasi: sedikit membesar sambil tirai teal memudar.
            val revealing = reveal.value < 1f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        // Lapisan skala hanya selama transisi; setelahnya aplikasi digambar tanpa lapisan tambahan.
                        if (revealing) Modifier.graphicsLayer {
                            val s = 0.94f + 0.06f * reveal.value
                            scaleX = s
                            scaleY = s
                        } else Modifier
                    )
            ) {
                PadunadaAppContent(viewModel)
            }
        } else if (introDone) {
            // Data tersimpan sedang dimuat di thread latar (biasanya sekejap).
            Box(
                modifier = Modifier.fillMaxSize().background(CreamBackground),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = VibrantOrange)
            }
        }
        if (!introDone) {
            PadunadaIntro(
                ready = ready,
                onFinished = {
                    scope.launch {
                        reveal.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
                        introDone = true
                    }
                },
                modifier = Modifier.graphicsLayer { alpha = 1f - reveal.value }
            )
        }
    }
}

@Composable
private fun PadunadaAppContent(viewModel: PadunadaViewModel) {
    val navController = rememberNavController()
    val currentRole by viewModel.currentRole.collectAsState()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val audienceBottomItems = listOf(
        BottomNavItem(PadunadaRoutes.EXPLORE, "Jelajah", Icons.Rounded.Explore),
        BottomNavItem(PadunadaRoutes.BANDS, "Band", Icons.Rounded.Groups),
        BottomNavItem(PadunadaRoutes.MY_TICKETS, "Tiket Saya", Icons.Rounded.ConfirmationNumber),
        BottomNavItem(PadunadaRoutes.DEMO_ACCOUNT, "Akun", Icons.Rounded.Person)
    )

    // Tiga tugas admin: validasi pembayaran, update jadwal, layanan pelanggan.
    val adminBottomItems = listOf(
        BottomNavItem(PadunadaRoutes.ADMIN_PAYMENTS, "Pembayaran", Icons.Rounded.Payments),
        BottomNavItem(PadunadaRoutes.ADMIN_MANAGE_CONCERTS, "Jadwal", Icons.Rounded.EditCalendar),
        BottomNavItem(PadunadaRoutes.ADMIN_INBOX, "Layanan", Icons.Rounded.SupportAgent),
        BottomNavItem(PadunadaRoutes.DEMO_ACCOUNT, "Akun", Icons.Rounded.AdminPanelSettings)
    )
    fun goToAdminTask(task: AdminTask) {
        val route = when (task) {
            AdminTask.PAYMENTS -> PadunadaRoutes.ADMIN_PAYMENTS
            AdminTask.SCHEDULE -> PadunadaRoutes.ADMIN_MANAGE_CONCERTS
            AdminTask.SERVICE -> PadunadaRoutes.ADMIN_INBOX
        }
        navController.navigate(route) {
            popUpTo(PadunadaRoutes.ADMIN_PAYMENTS) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val activeBottomItems = if (currentRole == UserRole.ADMIN) adminBottomItems else audienceBottomItems
    val showBottomBar = currentRoute in activeBottomItems.map { it.route }

    /**
     * Pindah ke tab bawah [route] (Jelajah, Band, Tiket Saya, Akun, atau tab Admin) dari mana pun —
     * tombol tab, tombol akun di bilah atas, atau menu di halaman Akun. Isi tab lama disimpan dan isi
     * tab tujuan dipulihkan. Membuka tab lewat navigate() biasa akan menumpuknya di atas tab aktif,
     * sehingga tab itu kemudian "terbawa" (mis. tab Band malah menampilkan Akun).
     */
    fun switchTab(route: String) {
        if (currentRoute == route) return
        navController.navigate(route) {
            // Akar tab peran aktif (Jelajah / Pembayaran), bukan start graf yang
            // bisa berbeda peran setelah aplikasi dibuka ulang.
            popUpTo(activeBottomItems.first().route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = CreamBackground,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = CardSurface,
                    tonalElevation = 4.dp
                ) {
                    activeBottomItems.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { if (!selected) switchTab(item.route) },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = VibrantOrange,
                                selectedTextColor = DeepTeal,
                                indicatorColor = OrangeSoftTint,
                                unselectedIconColor = MutedSlate,
                                unselectedTextColor = MutedSlate
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // Layar edge-to-edge tidak ikut mengecil otomatis saat keyboard muncul: beri jarak setinggi
                // keyboard (dikurangi navbar yang sudah tertutup keyboard) supaya kolom isian tetap terlihat.
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            // Peran tersimpan: admin dibuka di tab admin agar navigasi bawahnya tampil. Diingat sekali
            // supaya pergantian peran berikutnya (lewat Akun Demo) tidak membangun ulang graf navigasi.
            val startDestination = remember {
                when {
                    viewModel.currentAccount.value == null -> PadunadaRoutes.LOGIN
                    viewModel.currentRole.value == UserRole.ADMIN -> PadunadaRoutes.ADMIN_PAYMENTS
                    else -> PadunadaRoutes.EXPLORE
                }
            }
            // Sesi berakhir (keluar) dari layar mana pun: kembali ke halaman masuk dan kosongkan riwayat.
            val account by viewModel.currentAccount.collectAsState()
            LaunchedEffect(account) {
                if (account == null && navController.currentDestination?.route != PadunadaRoutes.LOGIN) {
                    navController.navigate(PadunadaRoutes.LOGIN) { popUpTo(0) { inclusive = true } }
                }
            }
            NavHost(
                navController = navController,
                startDestination = startDestination
            ) {
                // Halaman masuk: email, nomor HP (OTP), atau Google.
                composable(PadunadaRoutes.LOGIN) {
                    LoginScreen(
                        viewModel = viewModel,
                        onLoggedIn = { acc ->
                            val home = if (acc.role == UserRole.ADMIN) PadunadaRoutes.ADMIN_PAYMENTS else PadunadaRoutes.EXPLORE
                            navController.navigate(home) { popUpTo(0) { inclusive = true } }
                        }
                    )
                }

                // KT 01 Jelajah
                composable(PadunadaRoutes.EXPLORE) {
                    ExploreScreen(
                        viewModel = viewModel,
                        onOpenSearch = { navController.navigate(PadunadaRoutes.SEARCH) },
                        onOpenFilter = { navController.navigate(PadunadaRoutes.FILTER) },
                        onOpenBandDirectory = { navController.navigate(PadunadaRoutes.BANDS) },
                        onOpenConcertDetail = { id -> navController.navigate(PadunadaRoutes.concertDetail(id)) },
                        onQuickSelectZone = { concertId, categoryId ->
                            navController.navigate(PadunadaRoutes.selectTicket(concertId, categoryId))
                        },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) },
                        onOpenOrder = { code -> navController.navigate(PadunadaRoutes.orderConfirmation(code)) }
                    )
                }

                // KT 02 Hasil Pencarian
                composable(PadunadaRoutes.SEARCH) {
                    SearchResultsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenFilter = { navController.navigate(PadunadaRoutes.FILTER) },
                        onOpenConcertDetail = { id -> navController.navigate(PadunadaRoutes.concertDetail(id)) },
                        onOpenBandProfile = { bandId -> navController.navigate(PadunadaRoutes.bandProfile(bandId)) },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 03 Filter Konser
                composable(PadunadaRoutes.FILTER) {
                    FilterConcertsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenConcertDetail = { id -> navController.navigate(PadunadaRoutes.concertDetail(id)) },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 04 Direktori Band
                composable(PadunadaRoutes.BANDS) {
                    BandDirectoryScreen(
                        viewModel = viewModel,
                        onOpenBandProfile = { bandId -> navController.navigate(PadunadaRoutes.bandProfile(bandId)) },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 05 Profil Band
                composable(
                    route = PadunadaRoutes.BAND_PROFILE,
                    arguments = listOf(navArgument("bandId") { type = NavType.StringType })
                ) { entry ->
                    val bandId = entry.arguments?.getString("bandId") ?: ""
                    BandProfileScreen(
                        bandId = bandId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenConcertDetail = { id -> navController.navigate(PadunadaRoutes.concertDetail(id)) },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 06 Detail Konser
                composable(
                    route = PadunadaRoutes.CONCERT_DETAIL,
                    arguments = listOf(navArgument("concertId") { type = NavType.StringType })
                ) { entry ->
                    val concertId = entry.arguments?.getString("concertId") ?: ""
                    ConcertDetailScreen(
                        concertId = concertId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenVenueLocation = { navController.navigate(PadunadaRoutes.venueLocation(concertId)) },
                        onOpenSelectTicket = { catId ->
                            navController.navigate(PadunadaRoutes.selectTicket(concertId, catId))
                        },
                        onOpenBandProfile = { bandId -> navController.navigate(PadunadaRoutes.bandProfile(bandId)) },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 18 Lokasi Konser
                composable(
                    route = PadunadaRoutes.VENUE_LOCATION,
                    arguments = listOf(navArgument("concertId") { type = NavType.StringType })
                ) { entry ->
                    val concertId = entry.arguments?.getString("concertId") ?: ""
                    VenueLocationScreen(
                        concertId = concertId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenSelectTicket = {
                            navController.navigate(PadunadaRoutes.selectTicket(concertId))
                        },
                        onOpen3D = { navController.navigate(PadunadaRoutes.venue3d(concertId)) },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // Denah 3D: Pilih zona → Pilih kursi → Pandangan dari kursi
                composable(
                    route = PadunadaRoutes.VENUE_3D,
                    arguments = listOf(
                        navArgument("concertId") { type = NavType.StringType },
                        navArgument("categoryId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("seatId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("pov") {
                            type = NavType.BoolType
                            defaultValue = false
                        }
                    )
                ) { entry ->
                    val concertId = entry.arguments?.getString("concertId") ?: ""
                    Venue3DScreen(
                        concertId = concertId,
                        initialCategoryId = entry.arguments?.getString("categoryId"),
                        initialSeatId = entry.arguments?.getString("seatId"),
                        startInPov = entry.arguments?.getBoolean("pov") ?: false,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onChooseTicket = { catId ->
                            navController.navigate(PadunadaRoutes.selectTicket(concertId, catId)) {
                                // Bila datang dari Pilih Tiket, ganti layar itu agar tidak dobel di riwayat.
                                popUpTo(PadunadaRoutes.SELECT_TICKET) { inclusive = true }
                            }
                        },
                        onChooseSeat = { catId, seatId ->
                            navController.navigate(PadunadaRoutes.selectVipSeats(concertId, catId, seatId)) {
                                // Ganti layar kursi lama (bila datang dari sana) agar kursi dari 3D ikut terpilih.
                                popUpTo(PadunadaRoutes.SELECT_VIP_SEATS) { inclusive = true }
                            }
                        }
                    )
                }

                // KT 07 Pilih Tiket
                composable(
                    route = PadunadaRoutes.SELECT_TICKET,
                    arguments = listOf(
                        navArgument("concertId") { type = NavType.StringType },
                        navArgument("categoryId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    val concertId = entry.arguments?.getString("concertId") ?: ""
                    val initialCatId = entry.arguments?.getString("categoryId")
                    SelectTicketScreen(
                        concertId = concertId,
                        initialCategoryId = initialCatId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenVipSeatPicker = { catId ->
                            navController.navigate(PadunadaRoutes.selectVipSeats(concertId, catId))
                        },
                        onProceedToSummary = {
                            navController.navigate(PadunadaRoutes.ORDER_SUMMARY)
                        },
                        onOpenVenueLocation = {
                            navController.navigate(PadunadaRoutes.venueLocation(concertId))
                        },
                        onOpen3D = { catId, pov ->
                            navController.navigate(PadunadaRoutes.venue3d(concertId, catId, pov = pov))
                        },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 08 Pilih Kursi VIP
                composable(
                    route = PadunadaRoutes.SELECT_VIP_SEATS,
                    arguments = listOf(
                        navArgument("concertId") { type = NavType.StringType },
                        navArgument("categoryId") { type = NavType.StringType },
                        navArgument("seatId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    val concertId = entry.arguments?.getString("concertId") ?: ""
                    val categoryId = entry.arguments?.getString("categoryId") ?: ""
                    SelectVipSeatScreen(
                        concertId = concertId,
                        categoryId = categoryId,
                        initialSeatId = entry.arguments?.getString("seatId"),
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onProceedToSummary = {
                            navController.navigate(PadunadaRoutes.ORDER_SUMMARY)
                        },
                        onOpenSeat3D = { seatId ->
                            // Tanpa kursi terpilih: buka langkah pilih kursi; dengan kursi: langsung pandangan dari kursi.
                            navController.navigate(
                                PadunadaRoutes.venue3d(concertId, categoryId, seatId, pov = seatId != null)
                            )
                        },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 09 Ringkasan Pesanan
                composable(PadunadaRoutes.ORDER_SUMMARY) {
                    OrderSummaryScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOrderConfirmed = { orderCode ->
                            navController.navigate(PadunadaRoutes.orderConfirmation(orderCode)) {
                                popUpTo(PadunadaRoutes.EXPLORE) { saveState = false }
                            }
                        },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 10 Konfirmasi Pesanan
                composable(
                    route = PadunadaRoutes.ORDER_CONFIRMATION,
                    arguments = listOf(navArgument("orderCode") { type = NavType.StringType })
                ) { entry ->
                    val orderCode = entry.arguments?.getString("orderCode") ?: ""
                    OrderConfirmationScreen(
                        orderCode = orderCode,
                        viewModel = viewModel,
                        onOpenETicket = {
                            navController.navigate(PadunadaRoutes.eTicketDetail(orderCode)) {
                                popUpTo(PadunadaRoutes.EXPLORE) { saveState = false }
                            }
                        },
                        onOpenMyTickets = {
                            navController.navigate(PadunadaRoutes.MY_TICKETS) {
                                popUpTo(PadunadaRoutes.EXPLORE) { saveState = false }
                            }
                        },
                        onBackToExplore = {
                            navController.navigate(PadunadaRoutes.EXPLORE) {
                                popUpTo(PadunadaRoutes.EXPLORE) { inclusive = true }
                            }
                        }
                    )
                }

                // KT 11 Tiket Saya
                composable(PadunadaRoutes.MY_TICKETS) {
                    MyTicketsScreen(
                        viewModel = viewModel,
                        onOpenETicket = { orderCode ->
                            navController.navigate(PadunadaRoutes.eTicketDetail(orderCode))
                        },
                        onOpenPayment = { orderCode ->
                            navController.navigate(PadunadaRoutes.orderConfirmation(orderCode))
                        },
                        onOpenBuyerReport = { reportId ->
                            navController.navigate(PadunadaRoutes.buyerReportDetail(reportId))
                        },
                        onOpenExplore = {
                            navController.navigate(PadunadaRoutes.EXPLORE) {
                                popUpTo(PadunadaRoutes.EXPLORE) { inclusive = true }
                            }
                        },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 12 Detail E-tiket
                composable(
                    route = PadunadaRoutes.E_TICKET_DETAIL,
                    arguments = listOf(navArgument("orderCode") { type = NavType.StringType })
                ) { entry ->
                    val orderCode = entry.arguments?.getString("orderCode") ?: ""
                    ETicketDetailScreen(
                        orderCode = orderCode,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenPayment = { navController.navigate(PadunadaRoutes.orderConfirmation(orderCode)) },
                        onReportIssue = {
                            navController.navigate(PadunadaRoutes.reportIssue(orderCode))
                        },
                        onOpenReportDetail = { reportId ->
                            navController.navigate(PadunadaRoutes.buyerReportDetail(reportId))
                        },
                        onOpenConcertDetail = { concertId ->
                            navController.navigate(PadunadaRoutes.concertDetail(concertId))
                        },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 13 Laporkan Kendala
                composable(
                    route = PadunadaRoutes.REPORT_ISSUE,
                    arguments = listOf(navArgument("orderCode") { type = NavType.StringType })
                ) { entry ->
                    val orderCode = entry.arguments?.getString("orderCode") ?: ""
                    ReportIssueScreen(
                        orderCode = orderCode,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onReportSubmitted = { reportId ->
                            navController.navigate(PadunadaRoutes.buyerReportDetail(reportId)) {
                                popUpTo(PadunadaRoutes.eTicketDetail(orderCode)) { inclusive = false }
                            }
                        },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 14 Detail Laporan Pembeli
                composable(
                    route = PadunadaRoutes.BUYER_REPORT_DETAIL,
                    arguments = listOf(navArgument("reportId") { type = NavType.StringType })
                ) { entry ->
                    val reportId = entry.arguments?.getString("reportId") ?: ""
                    BuyerReportDetailScreen(
                        reportId = reportId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenETicket = { orderCode ->
                            navController.navigate(PadunadaRoutes.eTicketDetail(orderCode))
                        },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 17 Akun Demo
                composable(PadunadaRoutes.DEMO_ACCOUNT) {
                    DemoAccountScreen(
                        viewModel = viewModel,
                        onSwitchToAudience = {
                            navController.navigate(PadunadaRoutes.EXPLORE) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                        onSwitchToAdmin = {
                            navController.navigate(PadunadaRoutes.ADMIN_PAYMENTS) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                        onOpenMyTickets = {
                            switchTab(PadunadaRoutes.MY_TICKETS)
                        },
                        onOpenSampleReport = { navController.navigate(PadunadaRoutes.buyerReportDetail("LP-002")) },
                        onOpenAdminConcerts = { navController.navigate(PadunadaRoutes.ADMIN_MANAGE_CONCERTS) },
                        onOpenBands = {
                            switchTab(PadunadaRoutes.BANDS)
                        },
                        onOpenInfo = { doc -> navController.navigate(PadunadaRoutes.accountInfo(doc.key)) }
                    )
                }

                // Bantuan, kebijakan privasi, syarat & ketentuan (dari menu Akun).
                composable(
                    route = PadunadaRoutes.ACCOUNT_INFO,
                    arguments = listOf(navArgument("doc") { type = NavType.StringType })
                ) { entry ->
                    AccountInfoScreen(
                        doc = AccountInfoDoc.fromKey(entry.arguments?.getString("doc")),
                        onBack = { navController.popBackStack() }
                    )
                }

                // KT 15 Kotak Laporan Admin
                composable(PadunadaRoutes.ADMIN_INBOX) {
                    AdminInboxScreen(
                        viewModel = viewModel,
                        onOpenHandleReport = { reportId ->
                            navController.navigate(PadunadaRoutes.adminHandleReport(reportId))
                        },
                        onSelectTask = ::goToAdminTask,
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 16 Tangani Laporan
                composable(
                    route = PadunadaRoutes.ADMIN_HANDLE_REPORT,
                    arguments = listOf(navArgument("reportId") { type = NavType.StringType })
                ) { entry ->
                    val reportId = entry.arguments?.getString("reportId") ?: ""
                    AdminHandleReportScreen(
                        reportId = reportId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenPayment = { code -> navController.navigate(PadunadaRoutes.adminPaymentDetail(code)) },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // Admin Kelola Konser
                composable(PadunadaRoutes.ADMIN_MANAGE_CONCERTS) {
                    AdminManageConcertsScreen(
                        viewModel = viewModel,
                        onCreateNewDraft = {
                            navController.navigate(PadunadaRoutes.adminValidateSchedule(null))
                        },
                        onEditConcert = { concertId ->
                            navController.navigate(PadunadaRoutes.adminValidateSchedule(concertId))
                        },
                        onSelectTask = ::goToAdminTask,
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // Admin Validasi Pembayaran
                composable(PadunadaRoutes.ADMIN_PAYMENTS) {
                    AdminPaymentsScreen(
                        viewModel = viewModel,
                        onOpenPayment = { code -> navController.navigate(PadunadaRoutes.adminPaymentDetail(code)) },
                        onSelectTask = ::goToAdminTask,
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // Admin Detail Pembayaran
                composable(
                    route = PadunadaRoutes.ADMIN_PAYMENT_DETAIL,
                    arguments = listOf(navArgument("orderCode") { type = NavType.StringType })
                ) { entry ->
                    val orderCode = entry.arguments?.getString("orderCode") ?: ""
                    AdminPaymentDetailScreen(
                        orderCode = orderCode,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenReport = { reportId -> navController.navigate(PadunadaRoutes.adminHandleReport(reportId)) },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // Admin Validasi Jadwal
                composable(
                    route = PadunadaRoutes.ADMIN_VALIDATE_SCHEDULE,
                    arguments = listOf(
                        navArgument("concertId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    val concertId = entry.arguments?.getString("concertId")
                    AdminValidateScheduleScreen(
                        concertId = concertId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenAccount = { switchTab(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }
            }
        }
    }
}
