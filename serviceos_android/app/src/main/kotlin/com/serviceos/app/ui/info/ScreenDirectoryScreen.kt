package com.serviceos.app.ui.info

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.ui.components.*

data class SitemapPageEntry(
    val pageNumber: Int,
    val title: String,
    val group: String,
    val route: String
)

val ServicePro112Sitemap: List<SitemapPageEntry> = listOf(
    SitemapPageEntry(1, "Splash", "Core (1–22)", "splash"),
    SitemapPageEntry(2, "Sign In & MFA", "Core (1–22)", "login"),
    SitemapPageEntry(3, "Role Gateway", "Core (1–22)", "role_gateway"),
    SitemapPageEntry(4, "In-App Chat & VoIP", "Core (1–22)", "in_app_chat"),
    SitemapPageEntry(5, "System Utilities", "Core (1–22)", "common_utilities"),
    SitemapPageEntry(6, "Discover Home", "Core (1–22)", "customer_home"),
    SitemapPageEntry(7, "Global Search", "Core (1–22)", "customer_search"),
    SitemapPageEntry(8, "Category Feed", "Core (1–22)", "customer_category_feed"),
    SitemapPageEntry(9, "Service Detail", "Core (1–22)", "customer_service_detail"),
    SitemapPageEntry(10, "Booking Wizard", "Core (1–22)", "customer_booking_wizard"),
    SitemapPageEntry(11, "Live Dispatch Radar", "Core (1–22)", "customer_dispatch_radar"),
    SitemapPageEntry(12, "Work Order Completion", "Core (1–22)", "customer_completion"),
    SitemapPageEntry(13, "My Bookings", "Core (1–22)", "customer_my_bookings"),
    SitemapPageEntry(14, "Invoice Receipt", "Core (1–22)", "customer_invoice"),
    SitemapPageEntry(15, "Customer Profile", "Core (1–22)", "customer_profile"),
    SitemapPageEntry(16, "Support & Help", "Core (1–22)", "customer_support"),
    SitemapPageEntry(17, "Pro Radar Dashboard", "Core (1–22)", "tech_dashboard"),
    SitemapPageEntry(18, "60s Broadcast Alert", "Core (1–22)", "tech_broadcast"),
    SitemapPageEntry(19, "Job Execution & Proof", "Core (1–22)", "tech_job_execution"),
    SitemapPageEntry(20, "Earnings Wallet", "Core (1–22)", "tech_wallet"),
    SitemapPageEntry(21, "Pro Onboarding", "Core (1–22)", "tech_onboarding"),
    SitemapPageEntry(22, "Job Scorecard History", "Core (1–22)", "tech_history"),
    SitemapPageEntry(23, "Onboarding 1 - Find Technician", "Customer (23–67)", "customer_onboarding_1"),
    SitemapPageEntry(24, "Onboarding 2 - Book In 1 Minute", "Customer (23–67)", "customer_onboarding_2"),
    SitemapPageEntry(25, "Onboarding 3 - Trusted Verified", "Customer (23–67)", "customer_onboarding_3"),
    SitemapPageEntry(26, "Customer Language Selection", "Customer (23–67)", "customer_language"),
    SitemapPageEntry(27, "Top Rated Technicians", "Customer (23–67)", "customer_top_rated_techs"),
    SitemapPageEntry(28, "Emergency Booking", "Customer (23–67)", "customer_emergency_booking"),
    SitemapPageEntry(29, "Service History / Re-book", "Customer (23–67)", "customer_service_history"),
    SitemapPageEntry(30, "Saved Address List", "Customer (23–67)", "customer_saved_addresses"),
    SitemapPageEntry(31, "Add New Address", "Customer (23–67)", "customer_add_address"),
    SitemapPageEntry(32, "Booking Summary", "Customer (23–67)", "customer_booking_summary"),
    SitemapPageEntry(33, "Promo Code Apply", "Customer (23–67)", "customer_promo_apply"),
    SitemapPageEntry(34, "Payment Method Selection", "Customer (23–67)", "customer_payment_method"),
    SitemapPageEntry(35, "UPI Payment", "Customer (23–67)", "customer_upi_payment"),
    SitemapPageEntry(36, "Card Payment", "Customer (23–67)", "customer_card_payment"),
    SitemapPageEntry(37, "Payment Failed", "Customer (23–67)", "customer_payment_failed"),
    SitemapPageEntry(38, "Booking Confirmation", "Customer (23–67)", "customer_booking_confirmation"),
    SitemapPageEntry(39, "Booking Detail - Full Status", "Customer (23–67)", "customer_booking_detail"),
    SitemapPageEntry(40, "Voice Call UI", "Customer (23–67)", "customer_voice_call"),
    SitemapPageEntry(41, "Video Call UI", "Customer (23–67)", "customer_video_call"),
    SitemapPageEntry(42, "Tip Technician", "Customer (23–67)", "customer_tip_tech"),
    SitemapPageEntry(43, "Complaint For Booking", "Customer (23–67)", "customer_complaint"),
    SitemapPageEntry(44, "Refund Request", "Customer (23–67)", "customer_refund_request"),
    SitemapPageEntry(45, "Cancel Booking Reason", "Customer (23–67)", "customer_cancel_reason"),
    SitemapPageEntry(46, "Favourite Technicians", "Customer (23–67)", "customer_favourite_techs"),
    SitemapPageEntry(47, "Wallet & Transaction History", "Customer (23–67)", "customer_wallet"),
    SitemapPageEntry(48, "Customer Notification Screen", "Customer (23–67)", "customer_notifications"),
    SitemapPageEntry(49, "Edit Profile", "Customer (23–67)", "customer_edit_profile"),
    SitemapPageEntry(50, "Change Mobile Number", "Customer (23–67)", "customer_change_mobile"),
    SitemapPageEntry(51, "My Addresses - Edit / Delete", "Customer (23–67)", "customer_manage_addresses"),
    SitemapPageEntry(52, "Rate & Review Technician", "Customer (23–67)", "customer_rate_review"),
    SitemapPageEntry(53, "Share Booking - WhatsApp", "Customer (23–67)", "customer_share_booking"),
    SitemapPageEntry(54, "Share App - Refer & Earn", "Customer (23–67)", "customer_refer_earn"),
    SitemapPageEntry(55, "Referral Earnings Screen", "Customer (23–67)", "customer_referral_earnings"),
    SitemapPageEntry(56, "Offers & Coupons List", "Customer (23–67)", "customer_offers_list"),
    SitemapPageEntry(57, "Offer Detail Screen", "Customer (23–67)", "customer_offer_detail"),
    SitemapPageEntry(58, "Search Filter & Sort", "Customer (23–67)", "customer_filter_sort"),
    SitemapPageEntry(59, "Technician List - Near You", "Customer (23–67)", "customer_techs_near_you"),
    SitemapPageEntry(60, "Technician Profile - Full View", "Customer (23–67)", "customer_tech_profile_full"),
    SitemapPageEntry(61, "Service Packages / AMC Plans", "Customer (23–67)", "customer_amc_plans"),
    SitemapPageEntry(62, "AMC Plan Detail & Buy", "Customer (23–67)", "customer_amc_detail"),
    SitemapPageEntry(63, "Schedule For Later Booking", "Customer (23–67)", "customer_schedule_later"),
    SitemapPageEntry(64, "Repeat Booking", "Customer (23–67)", "customer_repeat_booking"),
    SitemapPageEntry(65, "Booking For Someone Else", "Customer (23–67)", "customer_book_someone_else"),
    SitemapPageEntry(66, "Add Family Member Profile", "Customer (23–67)", "customer_add_family"),
    SitemapPageEntry(67, "Emergency Contact Screen", "Customer (23–67)", "customer_emergency_contact"),
    SitemapPageEntry(68, "Technician Onboarding 1", "Technician (68–97)", "tech_onboarding_1"),
    SitemapPageEntry(69, "Technician Onboarding 2", "Technician (68–97)", "tech_onboarding_2"),
    SitemapPageEntry(70, "Technician Language Selection", "Technician (68–97)", "tech_language"),
    SitemapPageEntry(71, "New Job Request Detail", "Technician (68–97)", "tech_job_request_detail"),
    SitemapPageEntry(72, "Accept / Reject Job", "Technician (68–97)", "tech_accept_reject"),
    SitemapPageEntry(73, "Navigate To Customer - Map", "Technician (68–97)", "tech_navigate_map"),
    SitemapPageEntry(74, "Job In Progress", "Technician (68–97)", "tech_job_in_progress"),
    SitemapPageEntry(75, "Add Extra Charges / Material", "Technician (68–97)", "tech_extra_charges"),
    SitemapPageEntry(76, "Complete Job - Signature", "Technician (68–97)", "tech_complete_signature"),
    SitemapPageEntry(77, "My Jobs - Upcoming List", "Technician (68–97)", "tech_jobs_upcoming"),
    SitemapPageEntry(78, "My Jobs - Completed List", "Technician (68–97)", "tech_jobs_completed"),
    SitemapPageEntry(79, "My Jobs - Cancelled List", "Technician (68–97)", "tech_jobs_cancelled"),
    SitemapPageEntry(80, "Withdraw Money", "Technician (68–97)", "tech_withdraw_money"),
    SitemapPageEntry(81, "Payout History", "Technician (68–97)", "tech_payout_history"),
    SitemapPageEntry(82, "Availability ON / OFF", "Technician (68–97)", "tech_availability"),
    SitemapPageEntry(83, "Skills & Services Edit", "Technician (68–97)", "tech_skills_edit"),
    SitemapPageEntry(84, "Service Warranty Claim", "Technician (68–97)", "tech_warranty_claim"),
    SitemapPageEntry(85, "Work Photo Gallery", "Technician (68–97)", "tech_work_gallery"),
    SitemapPageEntry(86, "Leaderboard - Top Technician", "Technician (68–97)", "tech_leaderboard"),
    SitemapPageEntry(87, "Technician Documents Upload", "Technician (68–97)", "tech_documents"),
    SitemapPageEntry(88, "Technician Profile Edit", "Technician (68–97)", "tech_profile_edit"),
    SitemapPageEntry(89, "Technician ID Card View", "Technician (68–97)", "tech_id_card"),
    SitemapPageEntry(90, "Technician Settings", "Technician (68–97)", "tech_settings"),
    SitemapPageEntry(91, "Technician Notification Screen", "Technician (68–97)", "tech_notifications"),
    SitemapPageEntry(92, "Technician Help & Support", "Technician (68–97)", "tech_help_support"),
    SitemapPageEntry(93, "Technician Chat With Support", "Technician (68–97)", "tech_support_chat"),
    SitemapPageEntry(94, "Technician Referral", "Technician (68–97)", "tech_referral"),
    SitemapPageEntry(95, "Technician Incentive / Bonus", "Technician (68–97)", "tech_incentives"),
    SitemapPageEntry(96, "Technician Weekly Report", "Technician (68–97)", "tech_weekly_report"),
    SitemapPageEntry(97, "Technician Leave / Holiday", "Technician (68–97)", "tech_leave_holiday"),
    SitemapPageEntry(98, "About Us", "Info (98–112)", "info_about"),
    SitemapPageEntry(99, "How It Works", "Info (98–112)", "info_how_it_works"),
    SitemapPageEntry(100, "Jobs / Careers List", "Info (98–112)", "info_careers"),
    SitemapPageEntry(101, "Job Detail - Apply For Job", "Info (98–112)", "info_career_detail"),
    SitemapPageEntry(102, "Become A Technician - Join Us", "Info (98–112)", "info_join_tech"),
    SitemapPageEntry(103, "Technician Application Form", "Info (98–112)", "info_tech_apply"),
    SitemapPageEntry(104, "Our Services Info Page", "Info (98–112)", "info_services"),
    SitemapPageEntry(105, "Why Choose Us", "Info (98–112)", "info_why_us"),
    SitemapPageEntry(106, "Testimonials / Reviews", "Info (98–112)", "info_testimonials"),
    SitemapPageEntry(107, "Blog / Tips List", "Info (98–112)", "info_blog"),
    SitemapPageEntry(108, "Blog Detail Page", "Info (98–112)", "info_blog_detail"),
    SitemapPageEntry(109, "FAQ", "Info (98–112)", "info_faq"),
    SitemapPageEntry(110, "Terms & Conditions", "Info (98–112)", "info_terms"),
    SitemapPageEntry(111, "Privacy Policy", "Info (98–112)", "info_privacy"),
    SitemapPageEntry(112, "Contact Us", "Info (98–112)", "info_contact")
)

/** Interactive 112-Screen Explorer */
@Composable
fun ScreenDirectoryScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val extra = LocalExtraColors.current
    var search by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("All") }

    val filtered = ServicePro112Sitemap.filter { p ->
        (group == "All" || p.group == group) &&
            (search.isBlank() || p.title.contains(search, true) || p.pageNumber.toString() == search.trim())
    }

    SoScreen(title = "All 112 Mobile Screens", subtitle = "ServicePro OS complete sitemap explorer", onBack = onBack) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search by page number or title...") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Core (1–22)", "Customer (23–67)", "Technician (68–97)", "Info (98–112)").forEach { g ->
                    SoChip(g.substringBefore(" "), group == g) { group = g }
                }
            }
        }
        items(filtered, key = { it.pageNumber }) { entry ->
            SoListRow(
                icon = Icons.Default.PhoneAndroid,
                title = "Page ${entry.pageNumber} — ${entry.title}",
                subtitle = entry.group,
                accent = if (entry.group.startsWith("Technician")) extra.alertOrange else MaterialTheme.colorScheme.primary,
                onClick = { onNavigate(entry.route) }
            )
        }
    }
}
