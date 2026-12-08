package com.pocketbuddy.android.features.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.FrogMood
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.PocketFrogMascot
import com.pocketbuddy.android.domain.AppLanguage

enum class AuthMode {
    LOGIN,
    SIGN_UP
}

enum class LoginMethod {
    PHONE,
    EMAIL
}

enum class SocialAuthProvider {
    FACEBOOK,
    GMAIL
}

/**
 * Backend-ready payload models so PocketBuddy.Api (.NET 10) can plug directly into AuthScreen callbacks.
 */
data class PhoneLoginPayload(
    val dialCode: String,
    val phoneNumber: String,
    val useOtp: Boolean,
    val password: String?
)

data class EmailLoginPayload(
    val email: String,
    val password: String
)

data class SignUpPayload(
    val fullName: String,
    val dialCode: String,
    val phoneNumber: String,
    val email: String,
    val password: String
)

private data class DialCountry(
    val regionTag: String,
    val dialCode: String,
    val nameVi: String,
    val nameEn: String
)

private val supportedDialCountries = listOf(
    DialCountry("VN", "+84", "Việt Nam", "Vietnam"),
    DialCountry("FR", "+33", "Pháp", "France"),
    DialCountry("US", "+1", "Hoa Kỳ", "United States"),
    DialCountry("GB", "+44", "Vương quốc Anh", "United Kingdom"),
    DialCountry("JP", "+81", "Nhật Bản", "Japan")
)

// High-contrast accessible brand colors matching Facebook Blue & Gmail Red (both >= 4.7:1 with #FFFFFF)
private val FacebookBrandBlue = Color(0xFF166FE5)
private val GmailBrandRed = Color(0xFFD93025)

/**
 * Full-screen Login & Sign Up UI (UI-only / backend-ready).
 * Supports Phone (Password or 6-digit OTP), Email, Facebook (Blue), Gmail (Red),
 * Forgot Password sheet, and instant VI/EN bilingual switching.
 */
@Composable
fun AuthScreen(
    initialMode: AuthMode = AuthMode.LOGIN,
    isLoading: Boolean = false,
    serverError: String? = null,
    onClearServerError: () -> Unit = {},
    onLanguageChange: (AppLanguage) -> Unit,
    onBack: () -> Unit,
    onContinueOffline: () -> Unit,
    onPhoneLogin: (PhoneLoginPayload) -> Unit,
    onEmailLogin: (EmailLoginPayload) -> Unit,
    onSignUp: (SignUpPayload) -> Unit,
    onSocialLogin: (SocialAuthProvider, AuthMode) -> Unit,
    onVerifyOtp: (dialCode: String, phoneNumber: String, otpCode: String) -> Unit,
    onRequestPasswordReset: (contact: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val financeColors = LocalFinanceColors.current

    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var loginMethod by rememberSaveable { mutableStateOf(LoginMethod.EMAIL) }
    var usePhoneOtp by rememberSaveable { mutableStateOf(false) }

    // Login state
    var loginDialCode by rememberSaveable { mutableStateOf("+84") }
    var loginPhone by rememberSaveable { mutableStateOf("") }
    var loginEmail by rememberSaveable { mutableStateOf("") }
    var loginPassword by rememberSaveable { mutableStateOf("") }
    var loginPasswordVisible by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }

    // Sign Up state
    var signUpName by rememberSaveable { mutableStateOf("") }
    var signUpDialCode by rememberSaveable { mutableStateOf("+84") }
    var signUpPhone by rememberSaveable { mutableStateOf("") }
    var signUpEmail by rememberSaveable { mutableStateOf("") }
    var signUpPassword by rememberSaveable { mutableStateOf("") }
    var signUpConfirmPassword by rememberSaveable { mutableStateOf("") }
    var signUpPasswordVisible by remember { mutableStateOf(false) }
    var signUpConfirmVisible by remember { mutableStateOf(false) }
    var acceptedTerms by rememberSaveable { mutableStateOf(true) }
    var signUpError by remember { mutableStateOf<String?>(null) }

    // Sub-sheets
    var showOtpSheet by remember { mutableStateOf(false) }
    var showForgotSheet by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Minimal Top Bar: Back + Instant VI/EN Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = tr("Quay lại", "Back"),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            // Compact VI | EN toggle chip
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AppLanguage.entries.forEach { option ->
                        val active = lang == option
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onLanguageChange(option) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                        ) {
                            Text(
                                text = option.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Compact Brand Header with PocketFrog (slightly more compact in Sign Up to bring form up)
            val heroCircleSize = if (mode == AuthMode.LOGIN) 74.dp else 62.dp
            val heroFrogSize = if (mode == AuthMode.LOGIN) 64.dp else 54.dp
            Box(
                modifier = Modifier
                    .size(heroCircleSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                PocketFrogMascot(
                    mood = if (mode == AuthMode.LOGIN) FrogMood.WELCOME else FrogMood.HAPPY,
                    size = heroFrogSize,
                    showSparkles = true,
                    darkBackground = false,
                    animateIdle = true
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (mode == AuthMode.LOGIN) {
                    tr("Chào mừng trở lại", "Welcome back")
                } else {
                    tr("Tạo tài khoản PocketBuddy", "Create your account")
                },
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (mode == AuthMode.LOGIN) {
                    tr(
                        "Đăng nhập để sao lưu và đồng bộ các ví của bạn.",
                        "Sign in to back up and sync your wallets."
                    )
                } else {
                    tr(
                        "Bắt đầu quản lý tài chính an toàn trên mọi thiết bị.",
                        "Keep your finances safely synced across devices."
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Primary Auth Mode Switcher: [ Đăng nhập | Đăng ký ]
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        AuthMode.LOGIN to tr("Đăng nhập", "Sign in"),
                        AuthMode.SIGN_UP to tr("Đăng ký", "Sign up")
                    ).forEach { (tabMode, label) ->
                        val active = mode == tabMode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .clickable {
                                    mode = tabMode
                                    loginError = null
                                    signUpError = null
                                    onClearServerError()
                                },
                            shape = RoundedCornerShape(11.dp),
                            color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                            border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)) else null
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Main Form Card with smooth transition between Login & Sign Up
            PocketCard(modifier = Modifier.fillMaxWidth()) {
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = {
                        if (targetState == AuthMode.SIGN_UP) {
                            (slideInHorizontally { it / 5 } + fadeIn()) togetherWith
                                (slideOutHorizontally { -it / 5 } + fadeOut())
                        } else {
                            (slideInHorizontally { -it / 5 } + fadeIn()) togetherWith
                                (slideOutHorizontally { it / 5 } + fadeOut())
                        }
                    },
                    label = "auth_mode_content"
                ) { currentMode ->
                    if (currentMode == AuthMode.LOGIN) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Sub-method toggle: [ Email | Số điện thoại ]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MethodPillButton(
                                    label = "Email",
                                    icon = Icons.Rounded.Email,
                                    selected = loginMethod == LoginMethod.EMAIL,
                                    onClick = {
                                        loginMethod = LoginMethod.EMAIL
                                        loginError = null
                                        onClearServerError()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                MethodPillButton(
                                    label = tr("Số điện thoại", "Phone"),
                                    icon = Icons.Rounded.PhoneAndroid,
                                    selected = loginMethod == LoginMethod.PHONE,
                                    onClick = {
                                        loginMethod = LoginMethod.PHONE
                                        loginError = null
                                        onClearServerError()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (loginMethod == LoginMethod.PHONE) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = tr("Số điện thoại", "Phone number"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    PhoneNumberFieldRow(
                                        dialCode = loginDialCode,
                                        onDialCodeChange = { loginDialCode = it },
                                        phoneNumber = loginPhone,
                                        onPhoneNumberChange = {
                                            loginPhone = it.filter { ch -> ch.isDigit() || ch == ' ' }.take(14)
                                            loginError = null
                                        }
                                    )
                                }

                                AnimatedVisibility(visible = !usePhoneOtp) {
                                    PasswordInputField(
                                        label = tr("Mật khẩu", "Password"),
                                        value = loginPassword,
                                        onValueChange = {
                                            loginPassword = it
                                            loginError = null
                                        },
                                        visible = loginPasswordVisible,
                                        onToggleVisible = { loginPasswordVisible = !loginPasswordVisible },
                                        placeholder = tr("Nhập mật khẩu của bạn", "Enter your password")
                                    )
                                }

                                AnimatedVisibility(visible = usePhoneOtp) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Sms,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = tr(
                                                    "Gửi mã xác thực 6 chữ số qua SMS đến số điện thoại của bạn.",
                                                    "We'll send a 6-digit verification code via SMS to your phone."
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }

                                // Consistent secondary-action row directly beneath Password / OTP block
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                usePhoneOtp = !usePhoneOtp
                                                loginError = null
                                            },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (usePhoneOtp) Icons.Rounded.Lock else Icons.Rounded.Sms,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (usePhoneOtp) {
                                                    tr("Dùng mật khẩu", "Use password")
                                                } else {
                                                    tr("Dùng mã OTP SMS", "Use SMS code")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    if (!usePhoneOtp) {
                                        Text(
                                            text = tr("Quên mật khẩu?", "Forgot password?"),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { showForgotSheet = true }
                                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            } else {
                                // Email Login Form
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Email",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    OutlinedTextField(
                                        value = loginEmail,
                                        onValueChange = {
                                            loginEmail = it.trim()
                                            loginError = null
                                        },
                                        placeholder = { Text("name@example.com") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Email,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Email,
                                            imeAction = ImeAction.Next
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                PasswordInputField(
                                    label = tr("Mật khẩu", "Password"),
                                    value = loginPassword,
                                    onValueChange = {
                                        loginPassword = it
                                        loginError = null
                                    },
                                    visible = loginPasswordVisible,
                                    onToggleVisible = { loginPasswordVisible = !loginPasswordVisible },
                                    placeholder = tr("Nhập mật khẩu của bạn", "Enter your password")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = tr("Quên mật khẩu?", "Forgot password?"),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { showForgotSheet = true }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            val displayedLoginError = loginError ?: serverError
                            if (displayedLoginError != null) {
                                Text(
                                    text = displayedLoginError,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            // Primary Forest Login CTA
                            Button(
                                enabled = !isLoading,
                                onClick = {
                                    onClearServerError()
                                    if (loginMethod == LoginMethod.PHONE) {
                                        val digits = loginPhone.filter { it.isDigit() }
                                        if (digits.length < 8) {
                                            loginError = lang.tr(
                                                "Vui lòng nhập số điện thoại hợp lệ (tối thiểu 8 chữ số).",
                                                "Please enter a valid phone number (at least 8 digits)."
                                            )
                                        } else if (usePhoneOtp) {
                                            loginError = null
                                            showOtpSheet = true
                                        } else if (loginPassword.length < 6) {
                                            loginError = lang.tr(
                                                "Mật khẩu cần tối thiểu 6 ký tự.",
                                                "Password must be at least 6 characters."
                                            )
                                        } else {
                                            loginError = null
                                            onPhoneLogin(
                                                PhoneLoginPayload(
                                                    dialCode = loginDialCode,
                                                    phoneNumber = digits,
                                                    useOtp = false,
                                                    password = loginPassword
                                                )
                                            )
                                        }
                                    } else {
                                        if (!loginEmail.contains("@") || !loginEmail.contains(".")) {
                                            loginError = lang.tr(
                                                "Vui lòng nhập địa chỉ email hợp lệ.",
                                                "Please enter a valid email address."
                                            )
                                        } else if (loginPassword.isEmpty()) {
                                            loginError = lang.tr(
                                                "Vui lòng nhập mật khẩu.",
                                                "Please enter your password."
                                            )
                                        } else {
                                            loginError = null
                                            onEmailLogin(EmailLoginPayload(loginEmail.trim(), loginPassword))
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = when {
                                        isLoading -> tr("Đang đăng nhập...", "Signing in...")
                                        loginMethod == LoginMethod.PHONE && usePhoneOtp -> tr("Gửi mã OTP", "Send OTP code")
                                        else -> tr("Đăng nhập", "Sign in")
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        // SIGN UP FORM
                        val passwordStrength = evaluatePasswordStrength(signUpPassword)
                        val passwordsMismatch = signUpConfirmPassword.isNotEmpty() && signUpConfirmPassword != signUpPassword

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = tr("Họ và tên", "Full name"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedTextField(
                                    value = signUpName,
                                    onValueChange = {
                                        signUpName = it.take(40)
                                        signUpError = null
                                    },
                                    placeholder = { Text(tr("VD: Nguyễn Minh Anh", "e.g., Alex Morgan")) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Email",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedTextField(
                                    value = signUpEmail,
                                    onValueChange = {
                                        signUpEmail = it.trim()
                                        signUpError = null
                                        onClearServerError()
                                    },
                                    placeholder = { Text("name@example.com") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Email,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = tr("Số điện thoại (tùy chọn)", "Phone number (optional)"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                PhoneNumberFieldRow(
                                    dialCode = signUpDialCode,
                                    onDialCodeChange = { signUpDialCode = it },
                                    phoneNumber = signUpPhone,
                                    onPhoneNumberChange = {
                                        signUpPhone = it.filter { ch -> ch.isDigit() || ch == ' ' }.take(14)
                                        signUpError = null
                                    }
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PasswordInputField(
                                    label = tr("Mật khẩu", "Password"),
                                    value = signUpPassword,
                                    onValueChange = {
                                        signUpPassword = it
                                        signUpError = null
                                        onClearServerError()
                                    },
                                    visible = signUpPasswordVisible,
                                    onToggleVisible = { signUpPasswordVisible = !signUpPasswordVisible },
                                    placeholder = tr("≥ 8 ký tự, gồm HOA, thường & số", "8+ chars: A-Z, a-z & 0-9")
                                )
                                if (signUpPassword.isNotEmpty()) {
                                    val (strengthLabel, strengthColor) = when (passwordStrength) {
                                        1 -> tr("Yếu", "Weak") to financeColors.expense
                                        2 -> tr("Trung bình", "Fair") to financeColors.warning
                                        else -> tr("Mạnh", "Strong") to financeColors.income
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        for (bar in 1..3) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(
                                                        if (bar <= passwordStrength) strengthColor
                                                        else MaterialTheme.colorScheme.outlineVariant
                                                    )
                                            )
                                        }
                                        Text(
                                            text = strengthLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = strengthColor
                                        )
                                    }
                                }
                            }

                            PasswordInputField(
                                label = tr("Xác nhận mật khẩu", "Confirm password"),
                                value = signUpConfirmPassword,
                                onValueChange = {
                                    signUpConfirmPassword = it
                                    signUpError = null
                                },
                                visible = signUpConfirmVisible,
                                onToggleVisible = { signUpConfirmVisible = !signUpConfirmVisible },
                                placeholder = tr("Nhập lại mật khẩu", "Re-enter password"),
                                isError = passwordsMismatch
                            )
                            if (passwordsMismatch) {
                                Text(
                                    text = tr("Mật khẩu xác nhận chưa khớp.", "Passwords do not match."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            // Terms checkbox
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { acceptedTerms = !acceptedTerms },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = acceptedTerms,
                                    onCheckedChange = { acceptedTerms = it },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                                Text(
                                    text = tr(
                                        "Tôi đồng ý Điều khoản & Chính sách bảo mật",
                                        "I agree to the Terms & Privacy Policy"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            val displayedSignUpError = signUpError ?: serverError
                            if (displayedSignUpError != null) {
                                Text(
                                    text = displayedSignUpError,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Button(
                                enabled = !isLoading,
                                onClick = {
                                    onClearServerError()
                                    val digits = signUpPhone.filter { it.isDigit() }
                                    val emailTrimmed = signUpEmail.trim()
                                    val emailInvalid = emailTrimmed.isEmpty() || !emailTrimmed.contains("@") || !emailTrimmed.contains(".")
                                    val phoneInvalid = digits.isNotEmpty() && digits.length < 8
                                    val passwordValid = signUpPassword.length >= 8 &&
                                        signUpPassword.any { it.isUpperCase() } &&
                                        signUpPassword.any { it.isLowerCase() } &&
                                        signUpPassword.any { it.isDigit() }
                                    when {
                                        signUpName.isBlank() -> signUpError = lang.tr("Vui lòng nhập họ và tên.", "Please enter your full name.")
                                        emailInvalid -> signUpError = lang.tr("Vui lòng nhập địa chỉ email hợp lệ.", "Please enter a valid email address.")
                                        phoneInvalid -> signUpError = lang.tr("Số điện thoại cần tối thiểu 8 chữ số.", "Phone number must be at least 8 digits.")
                                        !passwordValid -> signUpError = lang.tr(
                                            "Mật khẩu cần tối thiểu 8 ký tự, gồm chữ hoa, chữ thường và chữ số.",
                                            "Password must be 8+ characters with uppercase, lowercase, and a digit."
                                        )
                                        signUpPassword != signUpConfirmPassword -> signUpError = lang.tr("Mật khẩu xác nhận chưa khớp.", "Passwords do not match.")
                                        !acceptedTerms -> signUpError = lang.tr("Vui lòng đồng ý điều khoản sử dụng.", "Please accept the terms to continue.")
                                        else -> {
                                            signUpError = null
                                            onSignUp(
                                                SignUpPayload(
                                                    fullName = signUpName.trim(),
                                                    dialCode = signUpDialCode,
                                                    phoneNumber = digits,
                                                    email = emailTrimmed,
                                                    password = signUpPassword
                                                )
                                            )
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = if (isLoading) tr("Đang tạo tài khoản...", "Creating account...") else tr("Tạo tài khoản", "Create account"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Divider: "hoặc tiếp tục với" / "or continue with"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    text = tr("hoặc tiếp tục với", "or continue with"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Branded Social Buttons: Facebook (Blue) & Gmail (Red)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SocialAuthButton(
                    provider = SocialAuthProvider.FACEBOOK,
                    text = if (mode == AuthMode.LOGIN) {
                        tr("Tiếp tục với Facebook", "Continue with Facebook")
                    } else {
                        tr("Đăng ký bằng Facebook", "Sign up with Facebook")
                    },
                    containerColor = FacebookBrandBlue,
                    onClick = { onSocialLogin(SocialAuthProvider.FACEBOOK, mode) }
                )

                SocialAuthButton(
                    provider = SocialAuthProvider.GMAIL,
                    text = if (mode == AuthMode.LOGIN) {
                        tr("Tiếp tục với Gmail", "Continue with Gmail")
                    } else {
                        tr("Đăng ký bằng Gmail", "Sign up with Gmail")
                    },
                    containerColor = GmailBrandRed,
                    onClick = { onSocialLogin(SocialAuthProvider.GMAIL, mode) }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Secondary mode switch & Offline mode escape hatch
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (mode == AuthMode.LOGIN) {
                        tr("Chưa có tài khoản?", "Don't have an account?")
                    } else {
                        tr("Đã có tài khoản?", "Already have an account?")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        mode = if (mode == AuthMode.LOGIN) AuthMode.SIGN_UP else AuthMode.LOGIN
                        loginError = null
                        signUpError = null
                    }
                ) {
                    Text(
                        text = if (mode == AuthMode.LOGIN) tr("Đăng ký ngay", "Sign up") else tr("Đăng nhập", "Sign in"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            TextButton(onClick = onContinueOffline) {
                Text(
                    text = tr("Tiếp tục dùng offline không cần đăng nhập", "Continue offline without an account"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showOtpSheet) {
        PhoneOtpVerificationSheet(
            dialCode = loginDialCode,
            phoneNumber = loginPhone.filter { it.isDigit() },
            onDismiss = { showOtpSheet = false },
            onConfirmOtp = { otp ->
                showOtpSheet = false
                onVerifyOtp(loginDialCode, loginPhone.filter { it.isDigit() }, otp)
            }
        )
    }

    if (showForgotSheet) {
        ForgotPasswordSheet(
            initialContact = if (loginMethod == LoginMethod.EMAIL) loginEmail else loginPhone,
            onDismiss = { showForgotSheet = false },
            onSubmit = { contact ->
                showForgotSheet = false
                onRequestPasswordReset(contact)
            }
        )
    }
}

@Composable
private fun MethodPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PhoneNumberFieldRow(
    dialCode: String,
    onDialCodeChange: (String) -> Unit,
    phoneNumber: String,
    onPhoneNumberChange: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var expanded by remember { mutableStateOf(false) }
    val selectedCountry = supportedDialCountries.firstOrNull { it.dialCode == dialCode }
        ?: supportedDialCountries.first()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            Surface(
                modifier = Modifier
                    .height(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { expanded = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (expanded) 1.5.dp else 1.dp,
                    color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = selectedCountry.regionTag,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = selectedCountry.dialCode,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
            ) {
                supportedDialCountries.forEach { country ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "${country.regionTag}  ${country.dialCode} · ${lang.tr(country.nameVi, country.nameEn)}",
                                fontWeight = if (country.dialCode == dialCode) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onDialCodeChange(country.dialCode)
                            expanded = false
                        }
                    )
                }
            }
        }

        OutlinedTextField(
            value = phoneNumber,
            onValueChange = onPhoneNumberChange,
            placeholder = { Text(tr("0912 345 678", "912 345 678")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next
            ),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PasswordInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    placeholder: String,
    isError: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                IconButton(onClick = onToggleVisible) {
                    Icon(
                        imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (visible) tr("Ẩn mật khẩu", "Hide password") else tr("Hiện mật khẩu", "Show password"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            isError = isError,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Branded Social Button with custom vector marks:
 * - Facebook: Signature Blue (#166FE5) with crisp white circle 'f' badge
 * - Gmail: Signature Red (#D93025) with crisp white Gmail 'M' envelope badge
 */
@Composable
private fun SocialAuthButton(
    provider: SocialAuthProvider,
    text: String,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            when (provider) {
                SocialAuthProvider.FACEBOOK -> FacebookBrandMark(badgeTint = containerColor)
                SocialAuthProvider.GMAIL -> GmailBrandMark(badgeTint = containerColor)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun FacebookBrandMark(badgeTint: Color) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val w = size.width
            val h = size.height
            // Clean geometric Facebook 'f'
            val stem = Path().apply {
                moveTo(w * 0.56f, h * 0.94f)
                lineTo(w * 0.56f, h * 0.34f)
                quadraticTo(w * 0.56f, h * 0.14f, w * 0.74f, h * 0.14f)
                lineTo(w * 0.84f, h * 0.14f)
            }
            drawPath(
                path = stem,
                color = badgeTint,
                style = Stroke(width = w * 0.19f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawLine(
                color = badgeTint,
                start = Offset(w * 0.34f, h * 0.50f),
                end = Offset(w * 0.80f, h * 0.50f),
                strokeWidth = w * 0.17f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun GmailBrandMark(badgeTint: Color) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val w = size.width
            val h = size.height
            // Clean geometric Gmail envelope 'M' mark matching Facebook badge proportions
            drawRoundRect(
                color = badgeTint.copy(alpha = 0.14f),
                topLeft = Offset(w * 0.04f, h * 0.14f),
                size = Size(w * 0.92f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
            )
            val mPath = Path().apply {
                moveTo(w * 0.10f, h * 0.80f)
                lineTo(w * 0.10f, h * 0.22f)
                lineTo(w * 0.50f, h * 0.55f)
                lineTo(w * 0.90f, h * 0.22f)
                lineTo(w * 0.90f, h * 0.80f)
            }
            drawPath(
                path = mPath,
                color = badgeTint,
                style = Stroke(width = w * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneOtpVerificationSheet(
    dialCode: String,
    phoneNumber: String,
    onDismiss: () -> Unit,
    onConfirmOtp: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var otpCode by remember { mutableStateOf("") }
    // Normalize local leading zero when paired with international dial code (e.g., +84 912 ••• 678)
    val intlDigits = phoneNumber.removePrefix("0").ifBlank { phoneNumber }
    val maskedPhone = if (intlDigits.length >= 6) {
        "$dialCode ${intlDigits.take(3)} ••• ${intlDigits.takeLast(3)}"
    } else {
        "$dialCode $intlDigits"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Xác thực mã OTP", "Verify SMS code"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr("Mã 6 số đã gửi tới $maskedPhone", "Enter the 6-digit code sent to $maskedPhone"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("Đóng", "Close"))
                }
            }

            // 6-digit OTP boxes backed by BasicTextField
            BasicTextField(
                value = otpCode,
                onValueChange = { raw ->
                    otpCode = raw.filter { it.isDigit() }.take(6)
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done
                ),
                decorationBox = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (i in 0 until 6) {
                            val ch = otpCode.getOrNull(i)?.toString() ?: ""
                            val focused = i == otpCode.length || (otpCode.length == 6 && i == 5)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (ch.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .border(
                                        width = if (focused) 1.5.dp else 1.dp,
                                        color = if (focused || ch.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = ch,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Chưa nhận được mã?", "Didn't receive a code?"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { otpCode = "" }) {
                    Text(
                        text = tr("Gửi lại mã", "Resend code"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Button(
                onClick = { onConfirmOtp(otpCode) },
                enabled = otpCode.length == 6,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = tr("Xác nhận đăng nhập", "Verify & sign in"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForgotPasswordSheet(
    initialContact: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var contact by remember { mutableStateOf(initialContact) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Khôi phục mật khẩu", "Reset password"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Nhập email hoặc số điện thoại đã đăng ký để nhận hướng dẫn đặt lại.",
                            "Enter your registered email or phone number to receive reset instructions."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("Đóng", "Close"))
                }
            }

            OutlinedTextField(
                value = contact,
                onValueChange = { contact = it },
                placeholder = { Text(tr("Email hoặc số điện thoại", "Email or phone number")) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onSubmit(contact.trim()) },
                enabled = contact.trim().length >= 5,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = tr("Gửi yêu cầu đặt lại", "Send reset instructions"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

private fun evaluatePasswordStrength(password: String): Int {
    if (password.length < 6) return 1
    var score = 1
    if (password.length >= 8) score += 1
    val hasDigit = password.any { it.isDigit() }
    val hasLetter = password.any { it.isLetter() }
    val hasSpecialOrUpper = password.any { it.isUpperCase() || !it.isLetterOrDigit() }
    if (hasDigit && hasLetter && hasSpecialOrUpper && password.length >= 8) {
        score = 3
    }
    return score.coerceIn(1, 3)
}
