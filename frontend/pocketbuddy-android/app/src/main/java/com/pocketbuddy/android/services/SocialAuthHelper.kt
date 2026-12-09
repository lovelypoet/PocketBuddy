package com.pocketbuddy.android.services

import androidx.activity.ComponentActivity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.FacebookSdk
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.pocketbuddy.android.BuildConfig
import com.pocketbuddy.android.domain.AppLanguage

/**
 * Coordinates native Android OAuth flows:
 * - Google Sign-In via Android Credential Manager -> Google ID Token -> POST /api/auth/google
 * - Facebook Login via Facebook Android SDK -> Facebook Access Token -> POST /api/auth/facebook
 */
object SocialAuthHelper {

    suspend fun requestGoogleIdToken(
        activity: ComponentActivity,
        lang: AppLanguage
    ): Result<String> {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (webClientId.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    lang.tr(
                        "Chưa cấu hình Google Web Client ID.",
                        "Google Web Client ID is not configured."
                    )
                )
            )
        }

        val credentialManager = CredentialManager.create(activity)
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        return try {
            val response = credentialManager.getCredential(
                context = activity,
                request = request
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                Result.success(googleCred.idToken)
            } else {
                Result.failure(
                    IllegalStateException(
                        lang.tr(
                            "Không nhận được mã xác thực từ tài khoản Google.",
                            "Could not retrieve Google ID token."
                        )
                    )
                )
            }
        } catch (_: GetCredentialCancellationException) {
            Result.failure(
                IllegalStateException(
                    lang.tr("Bạn đã hủy đăng nhập bằng Google.", "Google sign-in was canceled.")
                )
            )
        } catch (_: NoCredentialException) {
            Result.failure(
                IllegalStateException(
                    lang.tr(
                        "Thiết bị chưa có tài khoản Google khả dụng. Hãy đăng nhập Google trong Cài đặt máy trước.",
                        "No Google account available on this device. Please add a Google account in device Settings first."
                    )
                )
            )
        } catch (_: GoogleIdTokenParsingException) {
            Result.failure(
                IllegalStateException(
                    lang.tr("Mã xác thực Google không hợp lệ.", "Invalid Google ID token response.")
                )
            )
        } catch (err: GetCredentialException) {
            Result.failure(
                IllegalStateException(
                    err.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                        ?: lang.tr(
                            "Không thể mở cửa sổ đăng nhập Google. Vui lòng kiểm tra Google Play Services.",
                            "Unable to open Google sign-in. Please check Google Play Services."
                        )
                )
            )
        } catch (err: Exception) {
            Result.failure(
                IllegalStateException(
                    err.message?.takeIf { it.isNotBlank() }
                        ?: lang.tr("Đăng nhập Google thất bại.", "Google sign-in failed.")
                )
            )
        }
    }

    fun requestFacebookAccessToken(
        activity: ComponentActivity,
        callbackManager: CallbackManager,
        lang: AppLanguage,
        onResult: (Result<String>) -> Unit
    ) {
        val appId = BuildConfig.FACEBOOK_APP_ID.trim()
        val clientToken = BuildConfig.FACEBOOK_CLIENT_TOKEN.trim()
        if (appId.isBlank() || clientToken.isBlank()) {
            onResult(
                Result.failure(
                    IllegalStateException(
                        lang.tr(
                            "Chưa điền Facebook Client Token trong local.properties (facebook.clientToken).",
                            "Facebook Client Token is not configured in local.properties (facebook.clientToken)."
                        )
                    )
                )
            )
            return
        }

        try {
            if (!FacebookSdk.isInitialized()) {
                FacebookSdk.setApplicationId(appId)
                FacebookSdk.setClientToken(clientToken)
                @Suppress("DEPRECATION")
                FacebookSdk.sdkInitialize(activity.applicationContext)
                FacebookSdk.fullyInitialize()
            }
            val loginManager = LoginManager.getInstance()
            loginManager.unregisterCallback(callbackManager)
            loginManager.registerCallback(
                callbackManager,
                object : FacebookCallback<LoginResult> {
                    override fun onSuccess(result: LoginResult) {
                        val token = result.accessToken.token
                        if (token.isNotBlank()) {
                            onResult(Result.success(token))
                        } else {
                            onResult(
                                Result.failure(
                                    IllegalStateException(
                                        lang.tr(
                                            "Không nhận được token từ Facebook.",
                                            "Empty Facebook access token."
                                        )
                                    )
                                )
                            )
                        }
                    }

                    override fun onCancel() {
                        onResult(
                            Result.failure(
                                IllegalStateException(
                                    lang.tr("Bạn đã hủy đăng nhập bằng Facebook.", "Facebook login was canceled.")
                                )
                            )
                        )
                    }

                    override fun onError(error: FacebookException) {
                        onResult(
                            Result.failure(
                                IllegalStateException(
                                    error.message?.takeIf { it.isNotBlank() }
                                        ?: lang.tr("Đăng nhập Facebook thất bại.", "Facebook login failed.")
                                )
                            )
                        )
                    }
                }
            )
            loginManager.logInWithReadPermissions(
                activity,
                callbackManager,
                listOf("email", "public_profile")
            )
        } catch (err: Exception) {
            onResult(
                Result.failure(
                    IllegalStateException(
                        err.message?.takeIf { it.isNotBlank() }
                            ?: lang.tr("Không thể khởi chạy đăng nhập Facebook.", "Unable to start Facebook login.")
                    )
                )
            )
        }
    }
}
