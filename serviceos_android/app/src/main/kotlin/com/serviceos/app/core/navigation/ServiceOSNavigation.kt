package com.serviceos.app.core.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.*
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.serviceos.app.BuildConfig
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.BookingRepository
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.data.repository.ServiceRepository
import com.serviceos.app.ui.common.*
import com.serviceos.app.ui.customer.*
import com.serviceos.app.ui.info.*
import com.serviceos.app.ui.technician.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed class Screen(val route: String) {
    // Core 1-22
    object Splash : Screen("splash")
    object Login : Screen("login")
    object RoleGateway : Screen("role_gateway")
    object InAppChat : Screen("in_app_chat")
    object CommonUtilities : Screen("common_utilities")

    object CustomerHome : Screen("customer_home")
    object CustomerSearch : Screen("customer_search")
    object CustomerCategoryFeed : Screen("customer_category_feed")
    object CustomerServiceDetail : Screen("customer_service_detail")
    object CustomerBookingWizard : Screen("customer_booking_wizard")
    object CustomerDispatchRadar : Screen("customer_dispatch_radar")
    object CustomerCompletion : Screen("customer_completion")
    object CustomerMyBookings : Screen("customer_my_bookings")
    object CustomerInvoice : Screen("customer_invoice")
    object CustomerProfile : Screen("customer_profile")
    object CustomerSupport : Screen("customer_support")

    object TechDashboard : Screen("tech_dashboard")
    object TechBroadcast : Screen("tech_broadcast")
    object TechJobExecution : Screen("tech_job_execution")
    object TechWallet : Screen("tech_wallet")
    object TechOnboarding : Screen("tech_onboarding")
    object TechHistory : Screen("tech_history")

    // Customer 23-67
    object CustomerOnboarding1 : Screen("customer_onboarding_1")
    object CustomerOnboarding2 : Screen("customer_onboarding_2")
    object CustomerOnboarding3 : Screen("customer_onboarding_3")
    object CustomerLanguage : Screen("customer_language")
    object CustomerTopRatedTechs : Screen("customer_top_rated_techs")
    object CustomerEmergencyBooking : Screen("customer_emergency_booking")
    object CustomerServiceHistory : Screen("customer_service_history")
    object CustomerSavedAddresses : Screen("customer_saved_addresses")
    object CustomerAddAddress : Screen("customer_add_address")
    object CustomerBookingSummary : Screen("customer_booking_summary")
    object CustomerPromoApply : Screen("customer_promo_apply")
    object CustomerPaymentMethod : Screen("customer_payment_method")
    object CustomerUpiPayment : Screen("customer_upi_payment")
    object CustomerCardPayment : Screen("customer_card_payment")
    object CustomerPaymentFailed : Screen("customer_payment_failed")
    object CustomerBookingConfirmation : Screen("customer_booking_confirmation")
    object CustomerBookingDetail : Screen("customer_booking_detail")
    object CustomerVoiceCall : Screen("customer_voice_call")
    object CustomerVideoCall : Screen("customer_video_call")
    object CustomerTipTech : Screen("customer_tip_tech")
    object CustomerComplaint : Screen("customer_complaint")
    object CustomerRefundRequest : Screen("customer_refund_request")
    object CustomerCancelReason : Screen("customer_cancel_reason")
    object CustomerFavouriteTechs : Screen("customer_favourite_techs")
    object CustomerWallet : Screen("customer_wallet")
    object CustomerNotifications : Screen("customer_notifications")
    object CustomerEditProfile : Screen("customer_edit_profile")
    object CustomerChangeMobile : Screen("customer_change_mobile")
    object CustomerManageAddresses : Screen("customer_manage_addresses")
    object CustomerRateReview : Screen("customer_rate_review")
    object CustomerShareBooking : Screen("customer_share_booking")
    object CustomerReferEarn : Screen("customer_refer_earn")
    object CustomerReferralEarnings : Screen("customer_referral_earnings")
    object CustomerOffersList : Screen("customer_offers_list")
    object CustomerOfferDetail : Screen("customer_offer_detail")
    object CustomerFilterSort : Screen("customer_filter_sort")
    object CustomerTechsNearYou : Screen("customer_techs_near_you")
    object CustomerTechProfileFull : Screen("customer_tech_profile_full")
    object CustomerAmcPlans : Screen("customer_amc_plans")
    object CustomerAmcDetail : Screen("customer_amc_detail")
    object CustomerScheduleLater : Screen("customer_schedule_later")
    object CustomerRepeatBooking : Screen("customer_repeat_booking")
    object CustomerBookSomeoneElse : Screen("customer_book_someone_else")
    object CustomerAddFamily : Screen("customer_add_family")
    object CustomerEmergencyContact : Screen("customer_emergency_contact")

    // Technician 68-97
    object TechOnboarding1 : Screen("tech_onboarding_1")
    object TechOnboarding2 : Screen("tech_onboarding_2")
    object TechLanguage : Screen("tech_language")
    object TechJobRequestDetail : Screen("tech_job_request_detail")
    object TechAcceptReject : Screen("tech_accept_reject")
    object TechNavigateMap : Screen("tech_navigate_map")
    object TechJobInProgress : Screen("tech_job_in_progress")
    object TechExtraCharges : Screen("tech_extra_charges")
    object TechCompleteSignature : Screen("tech_complete_signature")
    object TechJobsUpcoming : Screen("tech_jobs_upcoming")
    object TechJobsCompleted : Screen("tech_jobs_completed")
    object TechJobsCancelled : Screen("tech_jobs_cancelled")
    object TechWithdrawMoney : Screen("tech_withdraw_money")
    object TechPayoutHistory : Screen("tech_payout_history")
    object TechAvailability : Screen("tech_availability")
    object TechSkillsEdit : Screen("tech_skills_edit")
    object TechWarrantyClaim : Screen("tech_warranty_claim")
    object TechWorkGallery : Screen("tech_work_gallery")
    object TechLeaderboard : Screen("tech_leaderboard")
    object TechDocuments : Screen("tech_documents")
    object TechProfileEdit : Screen("tech_profile_edit")
    object TechIdCard : Screen("tech_id_card")
    object TechSettings : Screen("tech_settings")
    object TechNotifications : Screen("tech_notifications")
    object TechHelpSupport : Screen("tech_help_support")
    object TechSupportChat : Screen("tech_support_chat")
    object TechReferral : Screen("tech_referral")
    object TechIncentives : Screen("tech_incentives")
    object TechWeeklyReport : Screen("tech_weekly_report")
    object TechLeaveHoliday : Screen("tech_leave_holiday")

    // Info 98-112 + Directory
    object InfoAbout : Screen("info_about")
    object InfoHowItWorks : Screen("info_how_it_works")
    object InfoCareers : Screen("info_careers")
    object InfoCareerDetail : Screen("info_career_detail")
    object InfoJoinTech : Screen("info_join_tech")
    object InfoTechApply : Screen("info_tech_apply")
    object InfoServices : Screen("info_services")
    object InfoWhyUs : Screen("info_why_us")
    object InfoTestimonials : Screen("info_testimonials")
    object InfoBlog : Screen("info_blog")
    object InfoBlogDetail : Screen("info_blog_detail")
    object InfoFaq : Screen("info_faq")
    object InfoTerms : Screen("info_terms")
    object InfoPrivacy : Screen("info_privacy")
    object InfoContact : Screen("info_contact")

    object ScreenDirectory : Screen("screen_directory")
}

@Composable
fun ServiceOSNavHost(
    navController: NavHostController,
    onThemeToggle: () -> Unit = {}
) {
    val navScope = rememberCoroutineScope()

    val performLogout: () -> Unit = {
        navScope.launch {
            runCatching { ApiClient.logout() }
            BookingRepository.clear()
            MobileFeatureRepository.clear()
            navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
        }
    }

    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.collect { entry ->
            val route = entry.destination.route ?: return@collect
            if (route == Screen.ScreenDirectory.route && !BuildConfig.DEBUG) {
                val role = ApiClient.getUserRole()?.uppercase()
                val safeDest = when (role) {
                    "TECHNICIAN" -> Screen.TechDashboard.route
                    "CUSTOMER" -> Screen.CustomerHome.route
                    else -> Screen.Login.route
                }
                navController.navigate(safeDest) { popUpTo(route) { inclusive = true } }
                return@collect
            }
            val isTechRoute = route.startsWith("tech_")
            val isCustomerProtected = route.startsWith("customer_") &&
                !route.startsWith("customer_onboarding_") &&
                route != "customer_language"
            if (isTechRoute || isCustomerProtected) {
                val role = ApiClient.getUserRole()?.uppercase()
                val token = ApiClient.getAccessToken()
                if (token.isNullOrBlank()) {
                    navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                } else if (isTechRoute && role != "TECHNICIAN") {
                    navController.navigate(Screen.CustomerHome.route) { popUpTo(route) { inclusive = true } }
                } else if (isCustomerProtected && role != "CUSTOMER") {
                    navController.navigate(Screen.TechDashboard.route) { popUpTo(route) { inclusive = true } }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        withTimeoutOrNull(4500L) {
            coroutineScope {
                launch { ApiClient.fetchSystemConfig() }
                launch { ServiceRepository.refreshFromBackend() }
            }
        }

        if (!ApiClient.getAccessToken().isNullOrBlank()) {
            val result = withTimeoutOrNull(4000L) { ApiClient.validateSession() }
            result?.onSuccess { res ->
                val data = res.optJSONObject("data")
                val user = data?.optJSONObject("user")
                val role = user?.optString("role")?.uppercase()
                BookingRepository.syncFromBackend()
                val autoTarget = when (role) {
                    "TECHNICIAN" -> Screen.TechDashboard.route
                    "CUSTOMER" -> Screen.CustomerHome.route
                    else -> {
                        ApiClient.clearTokens()
                        null
                    }
                }
                if (autoTarget != null && navController.currentDestination?.route == Screen.Splash.route) {
                    navController.navigate(autoTarget) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route,
        enterTransition = {
            fadeIn(animationSpec = tween(240)) +
                slideInHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing)) { it / 12 }
        },
        exitTransition = {
            fadeOut(animationSpec = tween(180)) +
                slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { -it / 16 }
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(240)) +
                slideInHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing)) { -it / 12 }
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(180)) +
                slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { it / 16 }
        }
    ) {
        // Core 1-5
        composable(Screen.Splash.route) {
            SplashScreen(onGetStarted = { navController.navigate(Screen.Login.route) })
        }
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = { role ->
                    navScope.launch {
                        BookingRepository.syncFromBackend()
                        ServiceRepository.refreshFromBackend()
                    }
                    val destination = when (role.uppercase()) {
                        "TECHNICIAN" -> Screen.TechDashboard.route
                        "CUSTOMER" -> Screen.CustomerHome.route
                        else -> {
                            ApiClient.clearTokens()
                            Screen.Login.route
                        }
                    }
                    navController.navigate(destination) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }
        composable(Screen.RoleGateway.route) {
            val role = ApiClient.getUserRole()?.uppercase()
            RoleGatewayScreen(
                onSelectCustomer = {
                    val target = when (role) {
                        "CUSTOMER" -> Screen.CustomerHome.route
                        "TECHNICIAN" -> Screen.TechDashboard.route
                        else -> Screen.Login.route
                    }
                    navController.navigate(target) { popUpTo(Screen.RoleGateway.route) { inclusive = true } }
                },
                onSelectTechnician = {
                    val target = when (role) {
                        "TECHNICIAN" -> Screen.TechDashboard.route
                        "CUSTOMER" -> Screen.CustomerHome.route
                        else -> Screen.Login.route
                    }
                    navController.navigate(target) { popUpTo(Screen.RoleGateway.route) { inclusive = true } }
                }
            )
        }
        composable(Screen.InAppChat.route) { InAppChatScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.CommonUtilities.route) {
            CommonUtilitiesScreen(
                onBack = { navController.popBackStack() },
                onThemeToggle = onThemeToggle,
                onOpenRoute = { r -> navController.navigate(r) },
                onLogout = performLogout
            )
        }

        // Core Customer 6-16
        composable(Screen.CustomerHome.route) {
            CustomerDiscoverScreen(
                onThemeToggle = onThemeToggle,
                onSearchClick = { navController.navigate(Screen.CustomerSearch.route) },
                onCategoryClick = { cat ->
                    ServiceRepository.selectCategory(cat)
                    navController.navigate(Screen.CustomerCategoryFeed.route)
                },
                onServiceClick = { svc ->
                    ServiceRepository.selectService(svc)
                    navController.navigate(Screen.CustomerServiceDetail.route)
                },
                onBookService = { svc ->
                    ServiceRepository.selectService(svc)
                    navController.navigate(Screen.CustomerBookingWizard.route)
                },
                onOpenBookings = { navController.navigate(Screen.CustomerMyBookings.route) },
                onOpenSupport = { navController.navigate(Screen.CustomerSupport.route) },
                onOpenProfile = { navController.navigate(Screen.CustomerProfile.route) },
                onOpenRoute = { r -> navController.navigate(r) }
            )
        }
        composable(Screen.CustomerSearch.route) {
            GlobalSearchScreen(
                onBack = { navController.popBackStack() },
                onServiceClick = { svc ->
                    ServiceRepository.selectService(svc)
                    navController.navigate(Screen.CustomerServiceDetail.route)
                }
            )
        }
        composable(Screen.CustomerCategoryFeed.route) {
            val cat = ServiceRepository.selectedCategory
            CategoryFeedScreen(
                categoryName = cat?.name ?: "Home Services",
                initialCategoryId = cat?.id,
                onBack = { navController.popBackStack() },
                onServiceClick = { svc ->
                    ServiceRepository.selectService(svc)
                    navController.navigate(Screen.CustomerServiceDetail.route)
                }
            )
        }
        composable(Screen.CustomerServiceDetail.route) {
            val svc = ServiceRepository.selectedService
            if (svc != null) {
                ServiceDetailScreen(
                    service = svc,
                    onBack = { navController.popBackStack() },
                    onBookNow = { navController.navigate(Screen.CustomerBookingWizard.route) }
                )
            } else {
                ServiceDetailScreen(
                    onBack = { navController.popBackStack() },
                    onBookNow = { navController.navigate(Screen.CustomerBookingWizard.route) }
                )
            }
        }
        composable(Screen.CustomerBookingWizard.route) {
            val svc = ServiceRepository.selectedService
            BookingWizardScreen(
                serviceId = svc?.id ?: "",
                serviceTitle = svc?.title ?: "On-Demand Home Service",
                categoryName = ServiceRepository.selectedCategory?.name ?: "Home Service",
                baseLabor = svc?.basePrice ?: 149.0,
                dispatchFee = 20.0,
                onBack = { navController.popBackStack() },
                onConfirmed = { navController.navigate(Screen.CustomerDispatchRadar.route) }
            )
        }
        composable(Screen.CustomerDispatchRadar.route) {
            val activeBooking = BookingRepository.activeBooking
            LiveDispatchRadarScreen(
                safetyPin = activeBooking?.safetyPin ?: "",
                onBack = { navController.popBackStack() },
                onChatClick = { navController.navigate(Screen.InAppChat.route) },
                onCompleteClick = { navController.navigate(Screen.CustomerCompletion.route) }
            )
        }
        composable(Screen.CustomerCompletion.route) {
            WorkOrderCompletionScreen(
                onBack = { navController.popBackStack() },
                onFinish = { navController.navigate(Screen.CustomerInvoice.route) }
            )
        }
        composable(Screen.CustomerMyBookings.route) {
            MyBookingsScreen(
                onBack = { navController.popBackStack() },
                onTrackLive = { booking ->
                    BookingRepository.selectBooking(booking)
                    navController.navigate(Screen.CustomerDispatchRadar.route)
                },
                onViewInvoice = { booking ->
                    BookingRepository.selectBooking(booking)
                    navController.navigate(Screen.CustomerInvoice.route)
                }
            )
        }
        composable(Screen.CustomerInvoice.route) {
            val activeBooking = BookingRepository.activeBooking
            InvoiceReceiptScreen(invoiceNo = activeBooking?.reference ?: "", onBack = { navController.popBackStack() })
        }
        composable(Screen.CustomerProfile.route) {
            CustomerProfileScreen(
                onBack = { navController.popBackStack() },
                onThemeToggle = onThemeToggle,
                onOpenUtilities = { navController.navigate(Screen.CommonUtilities.route) },
                onOpenRoute = { r -> navController.navigate(r) },
                onLogout = performLogout
            )
        }
        composable(Screen.CustomerSupport.route) {
            SupportHelpScreen(onBack = { navController.popBackStack() })
        }

        // Core Technician 17-22
        composable(Screen.TechDashboard.route) {
            TechDashboardScreen(
                onThemeToggle = onThemeToggle,
                onSimulateBroadcast = { navController.navigate(Screen.TechBroadcast.route) },
                onOpenWallet = { navController.navigate(Screen.TechWallet.route) },
                onOpenHistory = { navController.navigate(Screen.TechHistory.route) },
                onOpenOnboarding = { navController.navigate(Screen.TechOnboarding.route) },
                onOpenRoute = { r -> navController.navigate(r) }
            )
        }
        composable(Screen.TechBroadcast.route) {
            val activeBooking = BookingRepository.activeBooking
            val total = activeBooking?.totalAmount ?: 0.0
            TechBroadcastScreen(
                netPayout = if (total > 0.0) total * 0.85 else 0.0,
                escrowTotal = total,
                jobTitle = activeBooking?.serviceTitle ?: "Field Service Order",
                distanceText = activeBooking?.customerAddress?.ifBlank { "Verified Service Location" } ?: "Verified Service Location",
                onAccept = { navController.navigate(Screen.TechJobExecution.route) },
                onDecline = { navController.popBackStack() }
            )
        }
        composable(Screen.TechJobExecution.route) {
            val activeBooking = BookingRepository.activeBooking
            TechJobExecutionScreen(
                workOrderNumber = activeBooking?.reference ?: "",
                hourlyRate = activeBooking?.baseAmount ?: 149.0,
                onJobCompleted = { navController.navigate(Screen.TechWallet.route) },
                onOpenChat = { navController.navigate(Screen.InAppChat.route) }
            )
        }
        composable(Screen.TechWallet.route) { TechWalletScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.TechOnboarding.route) {
            TechOnboardingScreen(
                onBack = { navController.popBackStack() },
                onFinish = { navController.navigate(Screen.TechDashboard.route) }
            )
        }
        composable(Screen.TechHistory.route) { TechHistoryScreen(onBack = { navController.popBackStack() }) }

        // Customer 23-67
        composable(Screen.CustomerOnboarding1.route) {
            OnboardingFindTechScreen(
                onNext = { navController.navigate(Screen.CustomerOnboarding2.route) },
                onSkip = { navController.navigate(Screen.CustomerHome.route) }
            )
        }
        composable(Screen.CustomerOnboarding2.route) {
            OnboardingFastBookScreen(
                onNext = { navController.navigate(Screen.CustomerOnboarding3.route) },
                onBack = { navController.popBackStack() },
                onSkip = { navController.navigate(Screen.CustomerHome.route) }
            )
        }
        composable(Screen.CustomerOnboarding3.route) {
            OnboardingVerifiedScreen(
                onFinish = { navController.navigate(Screen.CustomerHome.route) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Screen.CustomerLanguage.route) {
            CustomerLanguageScreen(onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }
        composable(Screen.CustomerTopRatedTechs.route) {
            TopRatedTechniciansScreen(
                onBack = { navController.popBackStack() },
                onOpenProfile = { tech ->
                    MobileFeatureRepository.selectTech(tech)
                    navController.navigate(Screen.CustomerTechProfileFull.route)
                },
                onOpenFilter = { navController.navigate(Screen.CustomerFilterSort.route) },
                onBookNow = { navController.navigate(Screen.CustomerBookingWizard.route) }
            )
        }
        composable(Screen.CustomerEmergencyBooking.route) {
            EmergencyBookingScreen(
                onBack = { navController.popBackStack() },
                onContinueToSummary = { navController.navigate(Screen.CustomerBookingSummary.route) },
                onSelectAddress = { navController.navigate(Screen.CustomerSavedAddresses.route) }
            )
        }
        composable(Screen.CustomerServiceHistory.route) {
            ServiceHistoryRebookScreen(
                onBack = { navController.popBackStack() },
                onRebook = { navController.navigate(Screen.CustomerBookingWizard.route) },
                onScheduleLater = { navController.navigate(Screen.CustomerScheduleLater.route) },
                onRepeatBooking = { navController.navigate(Screen.CustomerRepeatBooking.route) }
            )
        }
        composable(Screen.CustomerSavedAddresses.route) {
            SavedAddressListScreen(
                onBack = { navController.popBackStack() },
                onAddAddress = { navController.navigate(Screen.CustomerAddAddress.route) },
                onAddressSelected = { navController.popBackStack() }
            )
        }
        composable(Screen.CustomerAddAddress.route) {
            AddNewAddressScreen(onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }
        composable(Screen.CustomerBookingSummary.route) {
            BookingSummaryScreen(
                onBack = { navController.popBackStack() },
                onApplyPromo = { navController.navigate(Screen.CustomerPromoApply.route) },
                onContinueToPayment = { navController.navigate(Screen.CustomerPaymentMethod.route) }
            )
        }
        composable(Screen.CustomerPromoApply.route) {
            PromoCodeApplyScreen(onBack = { navController.popBackStack() }, onApplied = { navController.popBackStack() })
        }
        composable(Screen.CustomerPaymentMethod.route) {
            PaymentMethodSelectionScreen(
                onBack = { navController.popBackStack() },
                onUpi = { navController.navigate(Screen.CustomerUpiPayment.route) },
                onCard = { navController.navigate(Screen.CustomerCardPayment.route) },
                onCashConfirmed = { navController.navigate(Screen.CustomerBookingConfirmation.route) }
            )
        }
        composable(Screen.CustomerUpiPayment.route) {
            UpiPaymentScreen(
                onBack = { navController.popBackStack() },
                onSuccess = { navController.navigate(Screen.CustomerBookingConfirmation.route) },
                onFailure = { navController.navigate(Screen.CustomerPaymentFailed.route) }
            )
        }
        composable(Screen.CustomerCardPayment.route) {
            CardPaymentScreen(
                onBack = { navController.popBackStack() },
                onSuccess = { navController.navigate(Screen.CustomerBookingConfirmation.route) },
                onFailure = { navController.navigate(Screen.CustomerPaymentFailed.route) }
            )
        }
        composable(Screen.CustomerPaymentFailed.route) {
            PaymentFailedScreen(
                onBack = { navController.popBackStack() },
                onRetry = { navController.popBackStack() },
                onChooseAnother = { navController.navigate(Screen.CustomerPaymentMethod.route) },
                onSupport = { navController.navigate(Screen.CustomerSupport.route) }
            )
        }
        composable(Screen.CustomerBookingConfirmation.route) {
            BookingConfirmationScreen(
                onTrackBooking = { navController.navigate(Screen.CustomerDispatchRadar.route) },
                onViewDetails = { navController.navigate(Screen.CustomerBookingDetail.route) },
                onShareWhatsApp = { navController.navigate(Screen.CustomerShareBooking.route) },
                onHome = { navController.navigate(Screen.CustomerHome.route) }
            )
        }
        composable(Screen.CustomerBookingDetail.route) {
            BookingDetailFullScreen(
                onBack = { navController.popBackStack() },
                onTrackLive = { navController.navigate(Screen.CustomerDispatchRadar.route) },
                onChat = { navController.navigate(Screen.InAppChat.route) },
                onVoiceCall = { navController.navigate(Screen.CustomerVoiceCall.route) },
                onVideoCall = { navController.navigate(Screen.CustomerVideoCall.route) },
                onCancel = { navController.navigate(Screen.CustomerCancelReason.route) },
                onInvoice = { navController.navigate(Screen.CustomerInvoice.route) },
                onComplaint = { navController.navigate(Screen.CustomerComplaint.route) }
            )
        }
        composable(Screen.CustomerVoiceCall.route) {
            VoiceCallUiScreen(onBack = { navController.popBackStack() }, onOpenChat = { navController.navigate(Screen.InAppChat.route) })
        }
        composable(Screen.CustomerVideoCall.route) {
            VideoCallUiScreen(
                onBack = { navController.popBackStack() },
                onFallbackVoice = { navController.navigate(Screen.CustomerVoiceCall.route) },
                onFallbackChat = { navController.navigate(Screen.InAppChat.route) }
            )
        }
        composable(Screen.CustomerTipTech.route) {
            TipTechnicianScreen(onBack = { navController.popBackStack() }, onDone = { navController.navigate(Screen.CustomerRateReview.route) })
        }
        composable(Screen.CustomerComplaint.route) {
            ComplaintForBookingScreen(onBack = { navController.popBackStack() }, onSubmitted = { navController.popBackStack() })
        }
        composable(Screen.CustomerRefundRequest.route) {
            RefundRequestScreen(onBack = { navController.popBackStack() }, onSubmitted = { navController.popBackStack() })
        }
        composable(Screen.CustomerCancelReason.route) {
            CancelBookingReasonScreen(onBack = { navController.popBackStack() }, onCancelled = { navController.navigate(Screen.CustomerMyBookings.route) })
        }
        composable(Screen.CustomerFavouriteTechs.route) {
            FavouriteTechniciansScreen(
                onBack = { navController.popBackStack() },
                onExplore = { navController.navigate(Screen.CustomerTechsNearYou.route) },
                onBook = { navController.navigate(Screen.CustomerBookingWizard.route) }
            )
        }
        composable(Screen.CustomerWallet.route) { CustomerWalletScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.CustomerNotifications.route) { CustomerNotificationsScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.CustomerEditProfile.route) {
            EditProfileScreen(onBack = { navController.popBackStack() }, onChangeMobile = { navController.navigate(Screen.CustomerChangeMobile.route) })
        }
        composable(Screen.CustomerChangeMobile.route) {
            ChangeMobileNumberScreen(onBack = { navController.popBackStack() }, onUpdated = { navController.popBackStack() })
        }
        composable(Screen.CustomerManageAddresses.route) {
            ManageAddressesScreen(onBack = { navController.popBackStack() }, onAddNew = { navController.navigate(Screen.CustomerAddAddress.route) })
        }
        composable(Screen.CustomerRateReview.route) {
            RateReviewTechnicianScreen(onBack = { navController.popBackStack() }, onSubmitted = { navController.navigate(Screen.CustomerMyBookings.route) })
        }
        composable(Screen.CustomerShareBooking.route) { ShareBookingWhatsAppScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.CustomerReferEarn.route) {
            ReferAndEarnScreen(onBack = { navController.popBackStack() }, onViewEarnings = { navController.navigate(Screen.CustomerReferralEarnings.route) })
        }
        composable(Screen.CustomerReferralEarnings.route) {
            ReferralEarningsScreen(onBack = { navController.popBackStack() }, onInviteMore = { navController.navigate(Screen.CustomerReferEarn.route) })
        }
        composable(Screen.CustomerOffersList.route) {
            OffersCouponsListScreen(
                onBack = { navController.popBackStack() },
                onSelectOffer = { o ->
                    MobileFeatureRepository.selectOffer(o)
                    navController.navigate(Screen.CustomerOfferDetail.route)
                }
            )
        }
        composable(Screen.CustomerOfferDetail.route) {
            OfferDetailScreen(onBack = { navController.popBackStack() }, onApplyToBooking = { navController.navigate(Screen.CustomerPromoApply.route) })
        }
        composable(Screen.CustomerFilterSort.route) {
            SearchFilterSortScreen(onBack = { navController.popBackStack() }, onApply = { navController.popBackStack() })
        }
        composable(Screen.CustomerTechsNearYou.route) {
            TechniciansNearYouScreen(
                onBack = { navController.popBackStack() },
                onOpenFilter = { navController.navigate(Screen.CustomerFilterSort.route) },
                onOpenProfile = { t ->
                    MobileFeatureRepository.selectTech(t)
                    navController.navigate(Screen.CustomerTechProfileFull.route)
                },
                onBookNow = { navController.navigate(Screen.CustomerBookingWizard.route) }
            )
        }
        composable(Screen.CustomerTechProfileFull.route) {
            TechnicianProfileFullScreen(onBack = { navController.popBackStack() }, onBookNow = { navController.navigate(Screen.CustomerBookingWizard.route) })
        }
        composable(Screen.CustomerAmcPlans.route) {
            ServicePackagesAmcScreen(
                onBack = { navController.popBackStack() },
                onSelectPlan = { p ->
                    MobileFeatureRepository.selectAmcPlan(p)
                    navController.navigate(Screen.CustomerAmcDetail.route)
                }
            )
        }
        composable(Screen.CustomerAmcDetail.route) {
            AmcPlanDetailBuyScreen(onBack = { navController.popBackStack() }, onPurchased = { navController.popBackStack() })
        }
        composable(Screen.CustomerScheduleLater.route) {
            ScheduleForLaterScreen(onBack = { navController.popBackStack() }, onConfirmed = { navController.navigate(Screen.CustomerBookingSummary.route) })
        }
        composable(Screen.CustomerRepeatBooking.route) {
            RepeatBookingScreen(onBack = { navController.popBackStack() }, onConfirmed = { navController.navigate(Screen.CustomerBookingSummary.route) })
        }
        composable(Screen.CustomerBookSomeoneElse.route) {
            BookForSomeoneElseScreen(
                onBack = { navController.popBackStack() },
                onAddFamily = { navController.navigate(Screen.CustomerAddFamily.route) },
                onContinue = { navController.navigate(Screen.CustomerBookingWizard.route) }
            )
        }
        composable(Screen.CustomerAddFamily.route) {
            AddFamilyMemberScreen(onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }
        composable(Screen.CustomerEmergencyContact.route) {
            EmergencyContactScreen(onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }

        // Technician 68-97
        composable(Screen.TechOnboarding1.route) {
            TechOnboardingIntroScreen(
                onNext = { navController.navigate(Screen.TechOnboarding2.route) },
                onSkip = { navController.navigate(Screen.TechOnboarding.route) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Screen.TechOnboarding2.route) {
            TechOnboardingEarningsScreen(
                onNext = { navController.navigate(Screen.TechLanguage.route) },
                onBack = { navController.popBackStack() },
                onSkip = { navController.navigate(Screen.TechOnboarding.route) }
            )
        }
        composable(Screen.TechLanguage.route) {
            TechLanguageSelectionScreen(
                onBack = { navController.popBackStack() },
                onContinue = { navController.navigate(Screen.TechOnboarding.route) }
            )
        }
        composable(Screen.TechJobRequestDetail.route) {
            NewJobRequestDetailScreen(
                onBack = { navController.popBackStack() },
                onRespond = { navController.navigate(Screen.TechAcceptReject.route) },
                onChat = { navController.navigate(Screen.InAppChat.route) }
            )
        }
        composable(Screen.TechAcceptReject.route) {
            AcceptRejectJobScreen(
                onBack = { navController.popBackStack() },
                onAccepted = { navController.navigate(Screen.TechNavigateMap.route) },
                onRejected = { navController.navigate(Screen.TechDashboard.route) }
            )
        }
        composable(Screen.TechNavigateMap.route) {
            NavigateToCustomerMapScreen(
                onBack = { navController.popBackStack() },
                onArrivedStartJob = { navController.navigate(Screen.TechJobInProgress.route) },
                onChat = { navController.navigate(Screen.InAppChat.route) }
            )
        }
        composable(Screen.TechJobInProgress.route) {
            JobInProgressScreen(
                onBack = { navController.popBackStack() },
                onAddExtraCharges = { navController.navigate(Screen.TechExtraCharges.route) },
                onProofAndPhotos = { navController.navigate(Screen.TechJobExecution.route) },
                onCompleteSignature = { navController.navigate(Screen.TechCompleteSignature.route) },
                onChatSupport = { navController.navigate(Screen.TechSupportChat.route) }
            )
        }
        composable(Screen.TechExtraCharges.route) {
            AddExtraChargesScreen(onBack = { navController.popBackStack() }, onSubmitted = { navController.popBackStack() })
        }
        composable(Screen.TechCompleteSignature.route) {
            CompleteJobSignatureScreen(onBack = { navController.popBackStack() }, onCompleted = { navController.navigate(Screen.TechJobsCompleted.route) })
        }
        composable(Screen.TechJobsUpcoming.route) {
            TechUpcomingJobsScreen(
                onBack = { navController.popBackStack() },
                onNavigate = { navController.navigate(Screen.TechNavigateMap.route) },
                onOpenDetail = { navController.navigate(Screen.TechJobInProgress.route) },
                onCompletedTab = { navController.navigate(Screen.TechJobsCompleted.route) },
                onCancelledTab = { navController.navigate(Screen.TechJobsCancelled.route) }
            )
        }
        composable(Screen.TechJobsCompleted.route) {
            TechCompletedJobsScreen(
                onBack = { navController.popBackStack() },
                onOpenScorecard = { navController.navigate(Screen.TechHistory.route) },
                onUpcomingTab = { navController.navigate(Screen.TechJobsUpcoming.route) },
                onCancelledTab = { navController.navigate(Screen.TechJobsCancelled.route) }
            )
        }
        composable(Screen.TechJobsCancelled.route) {
            TechCancelledJobsScreen(
                onBack = { navController.popBackStack() },
                onSupport = { navController.navigate(Screen.TechHelpSupport.route) },
                onUpcomingTab = { navController.navigate(Screen.TechJobsUpcoming.route) },
                onCompletedTab = { navController.navigate(Screen.TechJobsCompleted.route) }
            )
        }
        composable(Screen.TechWithdrawMoney.route) {
            TechWithdrawMoneyScreen(onBack = { navController.popBackStack() }, onPayoutHistory = { navController.navigate(Screen.TechPayoutHistory.route) })
        }
        composable(Screen.TechPayoutHistory.route) {
            TechPayoutHistoryScreen(onBack = { navController.popBackStack() }, onSupport = { navController.navigate(Screen.TechHelpSupport.route) })
        }
        composable(Screen.TechAvailability.route) {
            TechAvailabilityScreen(onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }
        composable(Screen.TechSkillsEdit.route) {
            TechSkillsServicesEditScreen(onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }
        composable(Screen.TechWarrantyClaim.route) {
            TechWarrantyClaimScreen(onBack = { navController.popBackStack() }, onChatSupport = { navController.navigate(Screen.TechSupportChat.route) })
        }
        composable(Screen.TechWorkGallery.route) { TechWorkPhotoGalleryScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.TechLeaderboard.route) {
            TechLeaderboardScreen(onBack = { navController.popBackStack() }, onWeeklyReport = { navController.navigate(Screen.TechWeeklyReport.route) })
        }
        composable(Screen.TechDocuments.route) { TechDocumentsUploadScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.TechProfileEdit.route) {
            TechProfileEditScreen(
                onBack = { navController.popBackStack() },
                onIdCard = { navController.navigate(Screen.TechIdCard.route) },
                onSkills = { navController.navigate(Screen.TechSkillsEdit.route) },
                onDocs = { navController.navigate(Screen.TechDocuments.route) }
            )
        }
        composable(Screen.TechIdCard.route) {
            TechIdCardViewScreen(onBack = { navController.popBackStack() }, onSupport = { navController.navigate(Screen.TechHelpSupport.route) })
        }
        composable(Screen.TechSettings.route) {
            TechSettingsScreen(
                onBack = { navController.popBackStack() },
                onThemeToggle = onThemeToggle,
                onLanguage = { navController.navigate(Screen.TechLanguage.route) },
                onAvailability = { navController.navigate(Screen.TechAvailability.route) },
                onWithdraw = { navController.navigate(Screen.TechWithdrawMoney.route) },
                onUtilities = { navController.navigate(Screen.CommonUtilities.route) },
                onLogout = performLogout
            )
        }
        composable(Screen.TechNotifications.route) { TechNotificationsScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.TechHelpSupport.route) {
            TechHelpSupportScreen(
                onBack = { navController.popBackStack() },
                onChatSupport = { navController.navigate(Screen.TechSupportChat.route) },
                onFaq = { navController.navigate(Screen.InfoFaq.route) },
                onContact = { navController.navigate(Screen.InfoContact.route) }
            )
        }
        composable(Screen.TechSupportChat.route) { TechSupportChatScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.TechReferral.route) {
            TechReferralScreen(onBack = { navController.popBackStack() }, onIncentives = { navController.navigate(Screen.TechIncentives.route) })
        }
        composable(Screen.TechIncentives.route) { TechIncentiveBonusScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.TechWeeklyReport.route) { TechWeeklyReportScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.TechLeaveHoliday.route) { TechLeaveHolidayScreen(onBack = { navController.popBackStack() }) }

        // Info 98-112 & Directory
        composable(Screen.InfoAbout.route) {
            AboutUsScreen(
                onBack = { navController.popBackStack() },
                onExploreServices = { navController.navigate(Screen.InfoServices.route) },
                onContact = { navController.navigate(Screen.InfoContact.route) }
            )
        }
        composable(Screen.InfoHowItWorks.route) {
            HowItWorksScreen(
                onBack = { navController.popBackStack() },
                onStartCustomer = { navController.navigate(Screen.CustomerHome.route) },
                onJoinTechnician = { navController.navigate(Screen.InfoJoinTech.route) }
            )
        }
        composable(Screen.InfoCareers.route) {
            JobsCareersListScreen(
                onBack = { navController.popBackStack() },
                onSelectRole = { r ->
                    MobileFeatureRepository.selectCareer(r)
                    navController.navigate(Screen.InfoCareerDetail.route)
                }
            )
        }
        composable(Screen.InfoCareerDetail.route) { JobDetailApplyScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.InfoJoinTech.route) {
            BecomeTechnicianJoinScreen(
                onBack = { navController.popBackStack() },
                onApplyForm = { navController.navigate(Screen.InfoTechApply.route) },
                onHowItWorks = { navController.navigate(Screen.InfoHowItWorks.route) }
            )
        }
        composable(Screen.InfoTechApply.route) { TechnicianApplicationFormScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.InfoServices.route) {
            OurServicesInfoScreen(
                onBack = { navController.popBackStack() },
                onExploreHome = { navController.navigate(Screen.CustomerHome.route) },
                onJoinPro = { navController.navigate(Screen.InfoJoinTech.route) }
            )
        }
        composable(Screen.InfoWhyUs.route) {
            WhyChooseUsScreen(
                onBack = { navController.popBackStack() },
                onTestimonials = { navController.navigate(Screen.InfoTestimonials.route) },
                onBook = { navController.navigate(Screen.CustomerHome.route) }
            )
        }
        composable(Screen.InfoTestimonials.route) {
            TestimonialsReviewsScreen(onBack = { navController.popBackStack() }, onExplore = { navController.navigate(Screen.CustomerHome.route) })
        }
        composable(Screen.InfoBlog.route) {
            BlogTipsListScreen(
                onBack = { navController.popBackStack() },
                onSelectArticle = { a ->
                    MobileFeatureRepository.selectBlog(a)
                    navController.navigate(Screen.InfoBlogDetail.route)
                }
            )
        }
        composable(Screen.InfoBlogDetail.route) {
            BlogDetailScreen(onBack = { navController.popBackStack() }, onMoreTips = { navController.navigate(Screen.InfoBlog.route) })
        }
        composable(Screen.InfoFaq.route) {
            FaqScreen(onBack = { navController.popBackStack() }, onContactSupport = { navController.navigate(Screen.InfoContact.route) })
        }
        composable(Screen.InfoTerms.route) {
            TermsConditionsScreen(onBack = { navController.popBackStack() }, onPrivacy = { navController.navigate(Screen.InfoPrivacy.route) })
        }
        composable(Screen.InfoPrivacy.route) {
            PrivacyPolicyScreen(onBack = { navController.popBackStack() }, onContact = { navController.navigate(Screen.InfoContact.route) })
        }
        composable(Screen.InfoContact.route) { ContactUsScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.ScreenDirectory.route) {
            if (BuildConfig.DEBUG) {
                ScreenDirectoryScreen(onBack = { navController.popBackStack() }, onNavigate = { r -> navController.navigate(r) })
            }
        }
    }
}
