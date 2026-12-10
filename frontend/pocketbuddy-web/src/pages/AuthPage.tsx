import { useEffect, useRef, useState } from 'react'
import { ArrowLeft, Eye, EyeOff, Loader2 } from 'lucide-react'
import { PocketFrogLogo } from '../components/PocketFrogLogo'
import { FACEBOOK_APP_ID, GOOGLE_WEB_CLIENT_ID } from '../services/api'
import { usePocketBuddy } from '../state/PocketBuddyProvider'

declare global {
  interface Window {
    google?: {
      accounts?: {
        id?: {
          initialize: (cfg: {
            client_id: string
            callback: (resp: { credential?: string }) => void
            auto_select?: boolean
          }) => void
          renderButton: (el: HTMLElement, opts: Record<string, unknown>) => void
        }
      }
    }
    FB?: {
      init: (cfg: { appId: string; cookie: boolean; xfbml: boolean; version: string }) => void
      login: (
        cb: (resp: { authResponse?: { accessToken?: string } }) => void,
        opts: { scope: string }
      ) => void
    }
  }
}

export function AuthPage({
  canGoBack = false,
  onBack,
  onSuccess,
}: {
  canGoBack?: boolean
  onBack?: () => void
  onSuccess?: () => void
}) {
  const {
    language,
    setLanguage,
    tr,
    isAuthLoading,
    authError,
    clearAuthError,
    loginWithEmail,
    registerWithEmail,
    loginWithGoogleIdToken,
    loginWithFacebookAccessToken,
    enterOfflineMode,
    showToast,
  } = usePocketBuddy()

  const [mode, setMode] = useState<'LOGIN' | 'SIGN_UP'>('LOGIN')
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [localError, setLocalError] = useState<string | null>(null)
  const [googleReady, setGoogleReady] = useState(false)
  const googleBtnRef = useRef<HTMLDivElement | null>(null)

  // Lazily load Google Identity Services script and render official Sign in with Google button
  useEffect(() => {
    if (!GOOGLE_WEB_CLIENT_ID) return
    let cancelled = false

    const initGoogle = () => {
      if (cancelled || !window.google?.accounts?.id || !googleBtnRef.current) return
      window.google.accounts.id.initialize({
        client_id: GOOGLE_WEB_CLIENT_ID,
        callback: async (resp) => {
          if (resp.credential) {
            const ok = await loginWithGoogleIdToken(resp.credential)
            if (ok) onSuccess?.()
          }
        },
      })
      googleBtnRef.current.innerHTML = ''
      window.google.accounts.id.renderButton(googleBtnRef.current, {
        theme: 'outline',
        size: 'large',
        shape: 'rectangular',
        width: 340,
        locale: language === 'vi' ? 'vi' : 'en',
        text: mode === 'LOGIN' ? 'signin_with' : 'signup_with',
      })
      setGoogleReady(true)
    }

    if (window.google?.accounts?.id) {
      initGoogle()
      return
    }

    const existing = document.getElementById('google-gsi-client')
    if (existing) {
      existing.addEventListener('load', initGoogle)
      return () => {
        cancelled = true
        existing.removeEventListener('load', initGoogle)
      }
    }

    const script = document.createElement('script')
    script.id = 'google-gsi-client'
    script.src = 'https://accounts.google.com/gsi/client'
    script.async = true
    script.defer = true
    script.onload = initGoogle
    document.head.appendChild(script)

    return () => {
      cancelled = true
    }
  }, [language, mode, loginWithGoogleIdToken, onSuccess])

  const handleFacebookLogin = () => {
    clearAuthError()
    setLocalError(null)
    if (window.location.protocol !== 'https:' && window.location.hostname !== 'localhost') {
      showToast(
        tr(
          'Đăng nhập Facebook trên web yêu cầu kết nối HTTPS.',
          'Facebook Login on web requires HTTPS.'
        ),
        'error'
      )
      return
    }
    if (window.location.protocol !== 'https:') {
      showToast(
        tr(
          'Meta chỉ bật Facebook Login Web trên link HTTPS (như Vercel). Hãy dùng Email hoặc Gmail khi chạy localhost nhé!',
          'Meta requires HTTPS (such as Vercel) for web Facebook Login. Use Email or Google on localhost.'
        ),
        'error'
      )
      return
    }

    const runFbLogin = () => {
      if (!window.FB) return
      window.FB.init({
        appId: FACEBOOK_APP_ID,
        cookie: false,
        xfbml: false,
        version: 'v21.0',
      })
      window.FB.login(
        async (resp) => {
          const token = resp.authResponse?.accessToken
          if (token) {
            const ok = await loginWithFacebookAccessToken(token)
            if (ok) onSuccess?.()
          }
        },
        { scope: 'public_profile,email' }
      )
    }

    if (window.FB) {
      runFbLogin()
      return
    }
    const script = document.createElement('script')
    script.src = 'https://connect.facebook.net/en_US/sdk.js'
    script.async = true
    script.defer = true
    script.onload = runFbLogin
    script.onerror = () =>
      showToast(tr('Không tải được Facebook SDK.', 'Could not load Facebook SDK.'), 'error')
    document.head.appendChild(script)
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setLocalError(null)
    clearAuthError()

    if (!email.trim().includes('@')) {
      setLocalError(tr('Vui lòng nhập địa chỉ email hợp lệ.', 'Please enter a valid email address.'))
      return
    }
    if (password.length < 8) {
      setLocalError(tr('Mật khẩu cần tối thiểu 8 ký tự.', 'Password must be at least 8 characters.'))
      return
    }
    if (mode === 'SIGN_UP' && password !== confirmPassword) {
      setLocalError(tr('Mật khẩu nhập lại chưa khớp.', 'Passwords do not match.'))
      return
    }

    const ok =
      mode === 'LOGIN'
        ? await loginWithEmail(email, password)
        : await registerWithEmail(fullName, email, password)
    if (ok) onSuccess?.()
  }

  const displayedError = localError || authError

  return (
    <div className="min-h-dvh flex flex-col bg-[var(--bg-canvas)]">
      {/* Full-bleed Forest Green Top Band to y = 0 */}
      <header className="bg-[var(--forest-deep)] text-white pb-safe-top">
        <div className="max-w-md mx-auto px-5 pt-4 pb-10">
          <div className="flex items-center justify-between gap-3">
            <div className="flex items-center gap-2.5">
              {canGoBack && onBack && (
                <button
                  type="button"
                  onClick={onBack}
                  className="pb-interactive p-1.5 -ml-1.5 rounded-lg text-white/85 hover:bg-white/10"
                  aria-label={tr('Quay lại', 'Back')}
                >
                  <ArrowLeft size={20} />
                </button>
              )}
              <PocketFrogLogo size={34} />
              <span className="text-lg font-extrabold tracking-tight">PocketBuddy</span>
            </div>

            {/* Connected VI / EN Switch */}
            <div
              role="group"
              aria-label={tr('Ngôn ngữ', 'Language')}
              className="inline-flex p-0.5 rounded-lg bg-white/12"
            >
              {(['vi', 'en'] as const).map((code) => (
                <button
                  key={code}
                  type="button"
                  onClick={() => setLanguage(code)}
                  className={`pb-interactive px-2.5 py-1 rounded-md pb-sm font-semibold ${
                    language === code
                      ? 'bg-white text-[var(--forest-deep)]'
                      : 'text-white/80 hover:text-white'
                  }`}
                >
                  {code.toUpperCase()}
                </button>
              ))}
            </div>
          </div>

          <div className="mt-7">
            <h1 className="text-2xl sm:text-[1.75rem] font-extrabold tracking-tight leading-tight">
              {mode === 'LOGIN'
                ? tr('Đăng nhập để đồng bộ sổ thu chi của bạn', 'Sign in to sync your finances')
                : tr('Tạo tài khoản PocketBuddy mới', 'Create your PocketBuddy account')}
            </h1>
            <p className="mt-2 pb-body text-white/80">
              {tr(
                'Dùng chung dữ liệu ví, giao dịch và ngân sách giữa iPhone, Android và máy tính.',
                'Keep wallets, transactions, and budgets in sync across iPhone, Android, and desktop.'
              )}
            </p>
          </div>
        </div>
      </header>

      {/* Elevated Auth Workspace */}
      <main className="flex-1 -mt-5 px-4 pb-10">
        <div className="max-w-md mx-auto bg-[var(--bg-surface)] rounded-2xl border border-[var(--border-hairline)] p-5 sm:p-6 shadow-xs">
          {/* Segmented Login / Sign Up Tabs */}
          <div
            role="tablist"
            className="grid grid-cols-2 p-1 rounded-xl bg-[var(--bg-subtle)] border border-[var(--border-hairline)] mb-5"
          >
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'LOGIN'}
              onClick={() => {
                setMode('LOGIN')
                setLocalError(null)
                clearAuthError()
              }}
              className={`pb-interactive py-2 rounded-lg pb-sm font-semibold ${
                mode === 'LOGIN'
                  ? 'bg-[var(--bg-surface)] text-[var(--forest-deep)] shadow-xs'
                  : 'text-[var(--ink-muted)] hover:text-[var(--ink-primary)]'
              }`}
            >
              {tr('Đăng nhập', 'Sign in')}
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'SIGN_UP'}
              onClick={() => {
                setMode('SIGN_UP')
                setLocalError(null)
                clearAuthError()
              }}
              className={`pb-interactive py-2 rounded-lg pb-sm font-semibold ${
                mode === 'SIGN_UP'
                  ? 'bg-[var(--bg-surface)] text-[var(--forest-deep)] shadow-xs'
                  : 'text-[var(--ink-muted)] hover:text-[var(--ink-primary)]'
              }`}
            >
              {tr('Tạo tài khoản', 'Sign up')}
            </button>
          </div>

          {displayedError && (
            <div className="mb-4 p-3 rounded-xl bg-red-50 border border-red-200 pb-sm text-red-900 font-medium">
              {displayedError}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-3.5">
            {mode === 'SIGN_UP' && (
              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                  {tr('Tên hiển thị', 'Display name')}
                </label>
                <input
                  type="text"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  placeholder={tr('VD: Bảo Phạm', 'e.g. Alex Nguyen')}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
                />
              </div>
            )}

            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                Email
              </label>
              <input
                type="email"
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@example.com"
                required
                className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
              />
            </div>

            <div>
              <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                {tr('Mật khẩu', 'Password')}
              </label>
              <div className="relative">
                <input
                  type={showPassword ? 'text' : 'password'}
                  autoComplete={mode === 'LOGIN' ? 'current-password' : 'new-password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder={tr('Tối thiểu 8 ký tự', 'At least 8 characters')}
                  required
                  className="w-full px-3.5 py-2.5 pr-11 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1.5 text-[var(--ink-muted)] hover:text-[var(--ink-primary)]"
                  aria-label={tr('Hiện hoặc ẩn mật khẩu', 'Toggle password visibility')}
                >
                  {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                </button>
              </div>
            </div>

            {mode === 'SIGN_UP' && (
              <div>
                <label className="block pb-sm font-semibold text-[var(--ink-muted)] mb-1">
                  {tr('Nhập lại mật khẩu', 'Confirm password')}
                </label>
                <input
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="new-password"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  placeholder={tr('Nhập lại mật khẩu', 'Repeat password')}
                  required
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-hairline)] pb-body text-[var(--ink-primary)] focus:outline-none focus:border-[var(--accent)]"
                />
              </div>
            )}

            <button
              type="submit"
              disabled={isAuthLoading}
              className="pb-interactive w-full py-3 rounded-xl bg-[var(--forest-deep)] text-white pb-body font-semibold hover:bg-[var(--forest-mid)] disabled:opacity-55 inline-flex items-center justify-center gap-2"
            >
              {isAuthLoading && <Loader2 size={18} className="animate-spin" />}
              {mode === 'LOGIN'
                ? tr('Đăng nhập & Đồng bộ', 'Sign in & Sync')
                : tr('Tạo tài khoản', 'Create account')}
            </button>
          </form>

          {/* Divider */}
          <div className="flex items-center gap-3 my-5">
            <div className="h-px flex-1 bg-[var(--border-hairline)]" />
            <span className="pb-sm text-[var(--ink-muted)]">
              {tr('Hoặc tiếp tục nhanh bằng', 'Or continue with')}
            </span>
            <div className="h-px flex-1 bg-[var(--border-hairline)]" />
          </div>

          {/* Social Sign-In Buttons */}
          <div className="space-y-2.5">
            <div className="flex justify-center min-h-[42px]">
              <div ref={googleBtnRef} className="flex justify-center w-full" />
              {!googleReady && (
                <p className="pb-sm text-[var(--ink-muted)] self-center">
                  {tr('Đang tải nút đăng nhập Google...', 'Loading Google Sign-In...')}
                </p>
              )}
            </div>

            <button
              type="button"
              onClick={handleFacebookLogin}
              disabled={isAuthLoading}
              className="pb-interactive w-full py-2.5 px-4 rounded-xl bg-[#166FE5] text-white pb-sm font-semibold hover:bg-[#1360C9] disabled:opacity-55"
            >
              {tr('Tiếp tục bằng Facebook', 'Continue with Facebook')}
            </button>
          </div>

          {!canGoBack && (
            <div className="mt-6 pt-4 border-t border-[var(--border-hairline)] text-center">
              <button
                type="button"
                onClick={enterOfflineMode}
                className="pb-interactive pb-sm font-semibold text-[var(--ink-muted)] hover:text-[var(--forest-deep)]"
              >
                {tr('Dùng thử ngoại tuyến (không cần tài khoản)', 'Continue offline without an account')}
              </button>
            </div>
          )}
        </div>
      </main>
    </div>
  )
}
