package com.serviceos.app.ui.common

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.serviceos.app.AppleOAuthBridge
import com.serviceos.app.BuildConfig
import com.serviceos.app.R
import com.serviceos.app.core.theme.DeepNavyTeal
import com.serviceos.app.core.theme.DeepNavyTealLight
import com.serviceos.app.core.theme.EmeraldGreen
import com.serviceos.app.core.theme.FreshGreen
import com.serviceos.app.core.theme.VibrantOrange
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.ui.components.AuthDarkGlassCard
import kotlinx.coroutines.launch
import java.net.URLEncoder

private enum class AuthSubFlow {
    SIGN_IN,
    CREATE_ACCOUNT,
    MFA_VERIFY,
    FORGOT_PASSWORD,
    RESET_PASSWORD,
    PASSWORD_UPDATED
}

/**
 * Page 2 — Sign In & MFA (plus Create Account, Forgot Password, Reset Password, Password Updated).
 * Strictly applies dark, clear translucent glassmorphism ONLY on authentication states.
 */
@Composable
fun LoginScreen(
    onLoginSuccess: (role: String) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDemoFlavor = BuildConfig.DEMO_MODE

    var flow by remember { mutableStateOf(AuthSubFlow.SIGN_IN) }
    var demoRole by remember { mutableStateOf("CUSTOMER") }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var resetToken by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var acceptedTerms by remember { mutableStateOf(true) }
    var totpCode by remember { mutableStateOf("") }
    var mfaSessionToken by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isDemoMode by remember { mutableStateOf(isDemoFlavor) }
    val pendingAppleToken by AppleOAuthBridge.pendingToken.collectAsState()

    LaunchedEffect(Unit) {
        ApiClient.fetchSystemConfig().onSuccess {
            isDemoMode = isDemoFlavor && ApiClient.isDemoMode
        }
    }

    LaunchedEffect(pendingAppleToken) {
        val token = pendingAppleToken
        if (!token.isNullOrBlank()) {
            AppleOAuthBridge.consume()
            errorMessage = null
            infoMessage = null
            isLoading = true
            val res = ApiClient.loginWithApple(token)
            isLoading = false
            res.onSuccess {
                val resolvedRole = ApiClient.getUserRole() ?: "CUSTOMER"
                onLoginSuccess(resolvedRole)
            }.onFailure { err ->
                errorMessage = err.message ?: "Sign in with Apple failed."
            }
        }
    }

    fun handleDemoLogin(role: String) {
        errorMessage = null
        infoMessage = null
        isLoading = true
        coroutineScope.launch {
            val result = ApiClient.demoLogin(role)
            isLoading = false
            result.onSuccess {
                val resolvedRole = ApiClient.getUserRole() ?: role
                onLoginSuccess(resolvedRole)
            }.onFailure { err ->
                errorMessage = err.message ?: "Demo sandbox login unavailable."
            }
        }
    }

    fun handleLogin() {
        if (isDemoFlavor) {
            handleDemoLogin(demoRole)
            return
        }
        val trimmedIdentifier = email.trim()
        val phoneDigits = trimmedIdentifier.filter { it.isDigit() }
        val isValidEmail = trimmedIdentifier.contains("@") && trimmedIdentifier.contains(".")
        val isValidPhone = !trimmedIdentifier.contains("@") && phoneDigits.length in 7..16
        if (!isValidEmail && !isValidPhone) {
            errorMessage = "Enter a valid email address or mobile number."
            return
        }
        if (password.length < 8) {
            errorMessage = "Password must be at least 8 characters."
            return
        }
        errorMessage = null
        infoMessage = null
        isLoading = true

        coroutineScope.launch {
            val result = ApiClient.login(trimmedIdentifier, password)
            isLoading = false
            result.onSuccess { res ->
                val data = res.optJSONObject("data")
                val status = data?.optString("status")
                if (status == "MFA_REQUIRED") {
                    val token = data.optString("mfaSessionToken")
                    if (!token.isNullOrBlank()) {
                        mfaSessionToken = token
                        flow = AuthSubFlow.MFA_VERIFY
                        return@onSuccess
                    }
                }
                if (!ApiClient.getAccessToken().isNullOrBlank()) {
                    val role = ApiClient.getUserRole() ?: "CUSTOMER"
                    onLoginSuccess(role)
                } else {
                    errorMessage = res.optJSONObject("error")?.optString("message") ?: "Login failed."
                }
            }.onFailure { err ->
                errorMessage = err.message ?: "Authentication failed. Please verify your credentials."
            }
        }
    }

    fun handleRegister() {
        if (isDemoFlavor) {
            handleDemoLogin(demoRole)
            return
        }
        val trimmedName = fullName.trim()
        val trimmedEmail = email.trim()
        val trimmedPhone = phone.trim()
        val phoneDigits = trimmedPhone.filter { it.isDigit() }

        if (trimmedName.length < 2) {
            errorMessage = "Please enter your full name."
            return
        }
        if (trimmedEmail.isBlank() && trimmedPhone.isBlank()) {
            errorMessage = "Please enter your email address or mobile number."
            return
        }
        if (trimmedEmail.isNotBlank() && (!trimmedEmail.contains("@") || !trimmedEmail.contains("."))) {
            errorMessage = "Please enter a valid email address."
            return
        }
        if (trimmedPhone.isNotBlank() && phoneDigits.length !in 7..16) {
            errorMessage = "Please enter a valid mobile number (7+ digits)."
            return
        }
        if (password.length < 8) {
            errorMessage = "Password must be at least 8 characters."
            return
        }
        if (password != confirmPassword) {
            errorMessage = "Passwords do not match."
            return
        }
        if (!acceptedTerms) {
            errorMessage = "Please accept Terms of Service and Privacy Policy."
            return
        }
        errorMessage = null
        isLoading = true

        coroutineScope.launch {
            val result = ApiClient.register(
                email = trimmedEmail.ifBlank { null },
                password = password,
                fullName = trimmedName,
                phone = trimmedPhone.ifBlank { null }
            )
            isLoading = false
            result.onSuccess {
                if (!ApiClient.getAccessToken().isNullOrBlank()) {
                    val role = ApiClient.getUserRole() ?: "CUSTOMER"
                    onLoginSuccess(role)
                } else {
                    infoMessage = "Account created. Please sign in."
                    flow = AuthSubFlow.SIGN_IN
                }
            }.onFailure { err ->
                errorMessage = err.message ?: "Registration failed."
            }
        }
    }

    fun handleGoogleSignIn() {
        if (isDemoFlavor) {
            handleDemoLogin(demoRole)
            return
        }
        val clientId = ApiClient.googleClientId.trim()
        if (clientId.isBlank()) {
            errorMessage = "Google Sign-In is ready — buyer must set GOOGLE_CLIENT_ID before Play Store launch."
            return
        }
        errorMessage = null
        infoMessage = null
        isLoading = true
        coroutineScope.launch {
            try {
                val cm = CredentialManager.create(context)
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val req = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val result = cm.getCredential(context, req)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                    val loginRes = ApiClient.loginWithGoogle(googleCred.idToken)
                    isLoading = false
                    loginRes.onSuccess {
                        val role = ApiClient.getUserRole() ?: "CUSTOMER"
                        onLoginSuccess(role)
                    }.onFailure { err ->
                        errorMessage = err.message ?: "Google Sign-In verification failed."
                    }
                } else {
                    isLoading = false
                    errorMessage = "Unsupported Google credential returned."
                }
            } catch (_: GetCredentialCancellationException) {
                isLoading = false
            } catch (e: Exception) {
                isLoading = false
                errorMessage = e.message ?: "Google Sign-In failed on this device."
            }
        }
    }

    fun handleAppleSignIn() {
        if (isDemoFlavor) {
            handleDemoLogin(demoRole)
            return
        }
        val clientId = ApiClient.appleClientId.trim()
        if (clientId.isBlank()) {
            errorMessage = "Sign in with Apple is ready — buyer must set APPLE_CLIENT_ID before store launch."
            return
        }
        errorMessage = null
        val redirectUri = URLEncoder.encode("${ApiClient.getBaseUrl()}/auth/oauth/apple/callback", "UTF-8")
        val encodedClientId = URLEncoder.encode(clientId, "UTF-8")
        val appleUrl =
            "https://appleid.apple.com/auth/authorize?client_id=$encodedClientId&redirect_uri=$redirectUri&response_type=id_token&response_mode=form_post&scope=name%20email"
        try {
            CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(appleUrl))
        } catch (e: Exception) {
            errorMessage = e.message ?: "Unable to open Sign in with Apple."
        }
    }

    fun handleVerifyMfa() {
        val trimmedCode = totpCode.trim()
        val token = mfaSessionToken
        if (token.isNullOrBlank()) {
            errorMessage = "MFA session expired. Please sign in again."
            flow = AuthSubFlow.SIGN_IN
            return
        }
        if (trimmedCode.length != 6) {
            errorMessage = "Enter the 6-digit verification code."
            return
        }
        errorMessage = null
        isLoading = true

        coroutineScope.launch {
            val result = ApiClient.verifyMfa(token, trimmedCode)
            isLoading = false
            result.onSuccess {
                if (!ApiClient.getAccessToken().isNullOrBlank()) {
                    val role = ApiClient.getUserRole() ?: "CUSTOMER"
                    onLoginSuccess(role)
                } else {
                    errorMessage = "Verification failed."
                }
            }.onFailure { err ->
                errorMessage = err.message ?: "Invalid 6-digit verification code."
            }
        }
    }

    fun handleRestoreSavedSession() {
        val refreshToken = ApiClient.getRefreshToken()
        if (refreshToken.isNullOrBlank()) {
            errorMessage = "No saved session found. Please sign in with your account."
            return
        }
        errorMessage = null
        isLoading = true
        coroutineScope.launch {
            val result = ApiClient.refreshToken()
            isLoading = false
            result.onSuccess {
                val role = ApiClient.getUserRole() ?: "CUSTOMER"
                onLoginSuccess(role)
            }.onFailure { err ->
                errorMessage = err.message ?: "Saved session expired. Please sign in again."
            }
        }
    }

    fun handleForgotPassword() {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isBlank() || !trimmedEmail.contains("@")) {
            errorMessage = "Enter your registered email address."
            return
        }
        errorMessage = null
        isLoading = true
        coroutineScope.launch {
            val res = ApiClient.forgotPassword(trimmedEmail)
            isLoading = false
            res.onSuccess {
                infoMessage = "If an account exists, reset instructions have been issued."
                flow = AuthSubFlow.RESET_PASSWORD
            }.onFailure {
                errorMessage = it.message ?: "Unable to request reset right now."
            }
        }
    }

    fun handleResetPassword() {
        if (resetToken.isBlank()) {
            errorMessage = "Enter the reset token from your email."
            return
        }
        if (password.length < 8 || password != confirmPassword) {
            errorMessage = "Enter a matching strong password (8+ characters)."
            return
        }
        errorMessage = null
        isLoading = true
        coroutineScope.launch {
            val res = ApiClient.resetPassword(resetToken.trim(), password)
            isLoading = false
            res.onSuccess {
                flow = AuthSubFlow.PASSWORD_UPDATED
            }.onFailure {
                errorMessage = it.message ?: "Reset failed. Check token and try again."
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = FreshGreen,
        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
        focusedLabelColor = FreshGreen,
        unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
        cursorColor = VibrantOrange,
        focusedContainerColor = Color.White.copy(alpha = 0.08f),
        unfocusedContainerColor = Color.White.copy(alpha = 0.06f)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF041A24), DeepNavyTeal, DeepNavyTealLight, Color(0xFF05202B))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .size(220.dp)
                .align(Alignment.TopEnd)
                .offset(x = 50.dp, y = 30.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(EmeraldGreen.copy(alpha = 0.40f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .size(200.dp)
                .align(Alignment.BottomStart)
                .offset(x = (-50).dp, y = (-30).dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(VibrantOrange.copy(alpha = 0.28f), Color.Transparent)))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Brand Header with Custom Logo
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.brand_logo),
                        contentDescription = "ServiceOS Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Service", color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
                        Text("OS", color = VibrantOrange, fontWeight = FontWeight.Black, fontSize = 22.sp)
                        if (isDemoFlavor) {
                            Spacer(Modifier.width(8.dp))
                            Surface(color = VibrantOrange, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    "LIVE DEMO",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        "Your Home. Our Priority.",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            // Dark Clear Translucent Glassmorphism Card (Auth Only)
            AuthDarkGlassCard {
                if (flow == AuthSubFlow.PASSWORD_UPDATED) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(68.dp).clip(CircleShape).background(FreshGreen),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
                        Text("Password Updated!", color = Color.White, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
                        Text(
                            "Your password has been securely updated.",
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = { flow = AuthSubFlow.SIGN_IN; password = ""; confirmPassword = "" },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Continue to Login  →", fontWeight = FontWeight.ExtraBold) }
                    }
                } else {
                    val heading = when (flow) {
                        AuthSubFlow.SIGN_IN -> if (isDemoFlavor) "Try Live Demo" else "Welcome Back"
                        AuthSubFlow.CREATE_ACCOUNT -> "Create Account"
                        AuthSubFlow.MFA_VERIFY -> "Verify Your Account"
                        AuthSubFlow.FORGOT_PASSWORD -> "Forgot Password?"
                        AuthSubFlow.RESET_PASSWORD -> "Create New Password"
                        AuthSubFlow.PASSWORD_UPDATED -> ""
                    }
                    val subheading = when (flow) {
                        AuthSubFlow.SIGN_IN ->
                            if (isDemoFlavor) "Enter any name, email, or phone and tap Sign In to explore live demo data"
                            else "Sign in with your email, mobile number, Google, or Apple ID"
                        AuthSubFlow.CREATE_ACCOUNT -> "Sign up with your email or mobile number"
                        AuthSubFlow.MFA_VERIFY -> "Enter the 6-digit authenticator code"
                        AuthSubFlow.FORGOT_PASSWORD -> "Enter your registered email to receive a reset link"
                        AuthSubFlow.RESET_PASSWORD -> "Choose a strong password for your account"
                        AuthSubFlow.PASSWORD_UPDATED -> ""
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                when (flow) {
                                    AuthSubFlow.MFA_VERIFY -> Icons.Default.MarkEmailRead
                                    AuthSubFlow.FORGOT_PASSWORD, AuthSubFlow.RESET_PASSWORD -> Icons.Default.LockReset
                                    else -> Icons.Default.Person
                                },
                                contentDescription = null,
                                tint = FreshGreen
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(heading, color = Color.White, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
                        Text(subheading, color = Color.White.copy(alpha = 0.74f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = Color(0xFFDC2626).copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFFF87171).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        ) {
                            Text(
                                errorMessage!!,
                                color = Color(0xFFFECACA),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (!infoMessage.isNullOrBlank()) {
                        Surface(
                            color = FreshGreen.copy(alpha = 0.20f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, FreshGreen.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        ) {
                            Text(
                                infoMessage!!,
                                color = Color(0xFFD1FAE5),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    when (flow) {
                        AuthSubFlow.SIGN_IN -> {
                            if (isDemoFlavor) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val custSelected = demoRole == "CUSTOMER"
                                    OutlinedButton(
                                        onClick = { demoRole = "CUSTOMER" },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (custSelected) EmeraldGreen else Color.Transparent,
                                            contentColor = Color.White
                                        ),
                                        border = BorderStroke(1.dp, if (custSelected) EmeraldGreen else Color.White.copy(alpha = 0.25f)),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Customer", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                                    val techSelected = demoRole == "TECHNICIAN"
                                    OutlinedButton(
                                        onClick = { demoRole = "TECHNICIAN" },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (techSelected) VibrantOrange else Color.Transparent,
                                            contentColor = Color.White
                                        ),
                                        border = BorderStroke(1.dp, if (techSelected) VibrantOrange else Color.White.copy(alpha = 0.25f)),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Technician", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                                }
                            }

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = {
                                    Text(if (isDemoFlavor) "Any Name, Email, or Mobile" else "Email Address or Mobile Number")
                                },
                                leadingIcon = { Icon(Icons.Default.AlternateEmail, null, tint = FreshGreen) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(if (isDemoFlavor) "Any Password (Optional)" else "Password") },
                                leadingIcon = { Icon(Icons.Default.Lock, null, tint = FreshGreen) },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility, null, tint = Color.White.copy(alpha = 0.7f))
                                    }
                                },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (!isDemoFlavor) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Text(
                                        "Forgot Password?",
                                        color = VibrantOrange,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.clickable { errorMessage = null; flow = AuthSubFlow.FORGOT_PASSWORD }
                                    )
                                }
                            }
                            Button(
                                onClick = { handleLogin() },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                if (isLoading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                else Text(if (isDemoFlavor) "Sign In to Demo  →" else "Sign In  →", fontWeight = FontWeight.ExtraBold)
                            }

                            if (!isDemoFlavor) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                ) {
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color.White.copy(alpha = 0.2f))
                                    Text(
                                        "  OR CONTINUE WITH  ",
                                        color = Color.White.copy(alpha = 0.65f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color.White.copy(alpha = 0.2f))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { handleGoogleSignIn() },
                                        enabled = !isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White.copy(alpha = 0.08f),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    ) {
                                        Text("G  Google", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { handleAppleSignIn() },
                                        enabled = !isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.Black.copy(alpha = 0.45f),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    ) {
                                        Text("  Apple", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text("Don't have an account? ", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "Sign Up",
                                        color = VibrantOrange,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                                        modifier = Modifier.clickable { errorMessage = null; flow = AuthSubFlow.CREATE_ACCOUNT }
                                    )
                                }
                            }
                        }

                        AuthSubFlow.CREATE_ACCOUNT -> {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Full Name") },
                                leadingIcon = { Icon(Icons.Default.Person, null, tint = FreshGreen) },
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email Address (Optional if Mobile provided)") },
                                leadingIcon = { Icon(Icons.Default.Email, null, tint = FreshGreen) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("Mobile Number (Optional if Email provided)") },
                                leadingIcon = { Icon(Icons.Default.Phone, null, tint = FreshGreen) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Password (8+ chars)") },
                                leadingIcon = { Icon(Icons.Default.Lock, null, tint = FreshGreen) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = { Text("Confirm Password") },
                                leadingIcon = { Icon(Icons.Default.Lock, null, tint = FreshGreen) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { acceptedTerms = !acceptedTerms }) {
                                Checkbox(
                                    checked = acceptedTerms,
                                    onCheckedChange = { acceptedTerms = it },
                                    colors = CheckboxDefaults.colors(checkedColor = EmeraldGreen)
                                )
                                Text(
                                    "I agree to the Terms of Service and Privacy Policy.",
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Button(
                                onClick = { handleRegister() },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                if (isLoading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                else Text("Create Account  →", fontWeight = FontWeight.ExtraBold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                Text("Already have an account? ", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Sign In",
                                    color = VibrantOrange,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                                    modifier = Modifier.clickable { errorMessage = null; flow = AuthSubFlow.SIGN_IN }
                                )
                            }
                        }

                        AuthSubFlow.MFA_VERIFY -> {
                            OutlinedTextField(
                                value = totpCode,
                                onValueChange = { if (it.length <= 6) totpCode = it.filter { ch -> ch.isDigit() } },
                                label = { Text("6-Digit Authenticator Code") },
                                leadingIcon = { Icon(Icons.Default.Key, null, tint = FreshGreen) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { handleVerifyMfa() },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) { Text("Verify & Continue  →", fontWeight = FontWeight.ExtraBold) }
                            TextButton(
                                onClick = { flow = AuthSubFlow.SIGN_IN; totpCode = "" },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) { Text("Back to Sign In", color = Color.White.copy(alpha = 0.8f)) }
                        }

                        AuthSubFlow.FORGOT_PASSWORD -> {
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Registered Email Address") },
                                leadingIcon = { Icon(Icons.Default.Email, null, tint = FreshGreen) },
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { handleForgotPassword() },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) { Text("Request Reset Link  →", fontWeight = FontWeight.ExtraBold) }
                            TextButton(
                                onClick = { flow = AuthSubFlow.SIGN_IN },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) { Text("Back to Sign In", color = Color.White.copy(alpha = 0.8f)) }
                        }

                        AuthSubFlow.RESET_PASSWORD -> {
                            val hasLen = password.length >= 8
                            val hasNum = password.any { it.isDigit() }
                            val hasUpper = password.any { it.isUpperCase() }
                            val strengthCount = listOf(hasLen, hasNum, hasUpper).count { it }

                            OutlinedTextField(
                                value = resetToken,
                                onValueChange = { resetToken = it },
                                label = { Text("Reset Token") },
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("New Password") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = { Text("Confirm Password") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            LinearProgressIndicator(
                                progress = { strengthCount / 3f },
                                color = if (strengthCount == 3) FreshGreen else VibrantOrange,
                                trackColor = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
                            )
                            Text(
                                if (strengthCount == 3) "Strength: Strong" else "Use 8+ chars, uppercase & number",
                                color = if (strengthCount == 3) FreshGreen else Color.White.copy(alpha = 0.75f),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Button(
                                onClick = { handleResetPassword() },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) { Text("Reset Password  →", fontWeight = FontWeight.ExtraBold) }
                        }

                        AuthSubFlow.PASSWORD_UPDATED -> Unit
                    }
                }
            }

            // Demo Sandbox Quick-Access (ONLY compiled/enabled in Demo APK)
            if (isDemoMode || isDemoFlavor) {
                Surface(
                    color = Color.White.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, FreshGreen.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "ONE-TAP DEMO SANDBOX",
                            color = FreshGreen,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { handleDemoLogin("CUSTOMER") },
                                enabled = !isLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Demo Customer", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { handleDemoLogin("TECHNICIAN") },
                                enabled = !isLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Demo Technician", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            // Quick Sign-In with Saved Refresh Token
            if (!ApiClient.getRefreshToken().isNullOrBlank()) {
                OutlinedButton(
                    onClick = { handleRestoreSavedSession() },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Quick Sign-In with Saved Session")
                }
            }
        }
    }
}
