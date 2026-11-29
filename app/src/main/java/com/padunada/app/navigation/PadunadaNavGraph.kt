package com.padunada.app.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.padunada.app.ui.screens.account.DemoAccountScreen
import com.padunada.app.ui.screens.admin.AdminHandleReportScreen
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
import com.padunada.app.ui.screens.audience.VenueLocationScreen
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel

object PadunadaRoutes {
    const val EXPLORE = "explore"
    const val SEARCH = "search"
    const val FILTER = "filter"
    const val BANDS = "bands"
    const val BAND_PROFILE = "band/{bandId}"
    const val CONCERT_DETAIL = "concert/{concertId}"
    const val VENUE_LOCATION = "venue/{concertId}"
    const val SELECT_TICKET = "select-ticket/{concertId}?categoryId={categoryId}"
    const val SELECT_VIP_SEATS = "select-seats/{concertId}/{categoryId}"
    const val ORDER_SUMMARY = "order-summary"
    const val ORDER_CONFIRMATION = "order-confirmation/{orderCode}"
    const val MY_TICKETS = "my-tickets"
    const val E_TICKET_DETAIL = "e-ticket/{orderCode}"
    const val REPORT_ISSUE = "report-issue/{orderCode}"
    const val BUYER_REPORT_DETAIL = "buyer-report/{reportId}"
    const val DEMO_ACCOUNT = "demo-account"
    const val ADMIN_INBOX = "admin-inbox"
    const val ADMIN_HANDLE_REPORT = "admin-handle-report/{reportId}"
    const val ADMIN_MANAGE_CONCERTS = "admin-manage-concerts"
    const val ADMIN_VALIDATE_SCHEDULE = "admin-validate-schedule?concertId={concertId}"

    fun bandProfile(bandId: String) = "band/${Uri.encode(bandId)}"
    fun concertDetail(concertId: String) = "concert/${Uri.encode(concertId)}"
    fun venueLocation(concertId: String) = "venue/${Uri.encode(concertId)}"
    fun selectTicket(concertId: String, categoryId: String? = null) =
        if (categoryId.isNullOrBlank()) "select-ticket/${Uri.encode(concertId)}"
        else "select-ticket/${Uri.encode(concertId)}?categoryId=${Uri.encode(categoryId)}"
    fun selectVipSeats(concertId: String, categoryId: String) =
        "select-seats/${Uri.encode(concertId)}/${Uri.encode(categoryId)}"
    fun orderConfirmation(orderCode: String) = "order-confirmation/${Uri.encode(orderCode)}"
    fun eTicketDetail(orderCode: String) = "e-ticket/${Uri.encode(orderCode)}"
    fun reportIssue(orderCode: String) = "report-issue/${Uri.encode(orderCode)}"
    fun buyerReportDetail(reportId: String) = "buyer-report/${Uri.encode(reportId)}"
    fun adminHandleReport(reportId: String) = "admin-handle-report/${Uri.encode(reportId)}"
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
    viewModel: PadunadaViewModel = viewModel()
) {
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

    val adminBottomItems = listOf(
        BottomNavItem(PadunadaRoutes.ADMIN_INBOX, "Laporan", Icons.Rounded.Inbox),
        BottomNavItem(PadunadaRoutes.ADMIN_MANAGE_CONCERTS, "Kelola Konser", Icons.Rounded.EditCalendar),
        BottomNavItem(PadunadaRoutes.DEMO_ACCOUNT, "Akun Demo", Icons.Rounded.AdminPanelSettings)
    )

    val activeBottomItems = if (currentRole == UserRole.ADMIN) adminBottomItems else audienceBottomItems
    val showBottomBar = currentRoute in activeBottomItems.map { it.route }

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
                            onClick = {
                                if (!selected) {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.startDestinationId) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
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
        ) {
            NavHost(
                navController = navController,
                startDestination = PadunadaRoutes.EXPLORE
            ) {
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 03 Filter Konser
                composable(PadunadaRoutes.FILTER) {
                    FilterConcertsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenConcertDetail = { id -> navController.navigate(PadunadaRoutes.concertDetail(id)) },
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 04 Direktori Band
                composable(PadunadaRoutes.BANDS) {
                    BandDirectoryScreen(
                        viewModel = viewModel,
                        onOpenBandProfile = { bandId -> navController.navigate(PadunadaRoutes.bandProfile(bandId)) },
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }

                // KT 08 Pilih Kursi VIP
                composable(
                    route = PadunadaRoutes.SELECT_VIP_SEATS,
                    arguments = listOf(
                        navArgument("concertId") { type = NavType.StringType },
                        navArgument("categoryId") { type = NavType.StringType }
                    )
                ) { entry ->
                    val concertId = entry.arguments?.getString("concertId") ?: ""
                    val categoryId = entry.arguments?.getString("categoryId") ?: ""
                    SelectVipSeatScreen(
                        concertId = concertId,
                        categoryId = categoryId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onProceedToSummary = {
                            navController.navigate(PadunadaRoutes.ORDER_SUMMARY)
                        },
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenBuyerReport = { reportId ->
                            navController.navigate(PadunadaRoutes.buyerReportDetail(reportId))
                        },
                        onOpenExplore = {
                            navController.navigate(PadunadaRoutes.EXPLORE) {
                                popUpTo(PadunadaRoutes.EXPLORE) { inclusive = true }
                            }
                        },
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onReportIssue = {
                            navController.navigate(PadunadaRoutes.reportIssue(orderCode))
                        },
                        onOpenReportDetail = { reportId ->
                            navController.navigate(PadunadaRoutes.buyerReportDetail(reportId))
                        },
                        onOpenConcertDetail = { concertId ->
                            navController.navigate(PadunadaRoutes.concertDetail(concertId))
                        },
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                            navController.navigate(PadunadaRoutes.ADMIN_INBOX) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                        onOpenMyTickets = { navController.navigate(PadunadaRoutes.MY_TICKETS) },
                        onOpenSampleReport = { navController.navigate(PadunadaRoutes.buyerReportDetail("LP-002")) },
                        onOpenAdminConcerts = { navController.navigate(PadunadaRoutes.ADMIN_MANAGE_CONCERTS) }
                    )
                }

                // KT 15 Kotak Laporan Admin
                composable(PadunadaRoutes.ADMIN_INBOX) {
                    AdminInboxScreen(
                        viewModel = viewModel,
                        onOpenHandleReport = { reportId ->
                            navController.navigate(PadunadaRoutes.adminHandleReport(reportId))
                        },
                        onOpenManageConcerts = {
                            navController.navigate(PadunadaRoutes.ADMIN_MANAGE_CONCERTS)
                        },
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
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
                        onOpenAccount = { navController.navigate(PadunadaRoutes.DEMO_ACCOUNT) }
                    )
                }
            }
        }
    }
}
