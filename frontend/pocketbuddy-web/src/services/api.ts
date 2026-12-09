import axios, { AxiosError } from 'axios'
import type {
  AppLanguage,
  AuthSession,
  SyncRequestPayload,
  SyncResponsePayload,
  UserProfile,
} from '../domain/types'

export const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || 'https://pocketbuddy-api-vuns.onrender.com'
).replace(/\/+$/, '')

export const GOOGLE_WEB_CLIENT_ID =
  import.meta.env.VITE_GOOGLE_CLIENT_ID ||
  '997925479962-0iugnd5499ga22tcnrojbrthgah83hu3.apps.googleusercontent.com'

export const FACEBOOK_APP_ID =
  import.meta.env.VITE_FACEBOOK_APP_ID || '1689222949281723'

const http = axios.create({
  baseURL: API_BASE_URL,
  timeout: 45_000,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
})

export class ApiError extends Error {
  status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
    this.name = 'ApiError'
  }
}

function getDeviceName(): string {
  const ua = typeof navigator !== 'undefined' ? navigator.userAgent : ''
  if (/iPhone|iPad|iPod/i.test(ua)) return 'PocketBuddy iOS Web'
  if (/Android/i.test(ua)) return 'PocketBuddy Android Web'
  if (/Mac/i.test(ua)) return 'PocketBuddy Mac Web'
  return 'PocketBuddy Web'
}

function toApiError(err: unknown): ApiError {
  if (err instanceof ApiError) return err
  if (axios.isAxiosError(err)) {
    const axErr = err as AxiosError<{ detail?: string; title?: string; message?: string; errors?: Record<string, string[]> }>
    const status = axErr.response?.status ?? 0
    const data = axErr.response?.data
    let serverMsg = data?.detail || data?.message || data?.title || ''
    if (!serverMsg && data?.errors) {
      const firstList = Object.values(data.errors)[0]
      if (firstList?.length) serverMsg = firstList[0]
    }
    return new ApiError(status, serverMsg || axErr.message || 'Network error')
  }
  return new ApiError(0, err instanceof Error ? err.message : 'Unexpected error')
}

export function localizeApiError(err: unknown, lang: AppLanguage): string {
  const apiErr = toApiError(err)
  const raw = apiErr.message.toLowerCase()
  if (apiErr.status === 0) {
    return lang === 'vi'
      ? 'Không kết nối được tới máy chủ. Kiểm tra mạng hoặc đợi máy chủ Render khởi động lại (khoảng 30 giây).'
      : 'Could not reach the server. Check your internet or wait ~30s for the Render server to wake up.'
  }
  if (apiErr.status === 401) {
    if (raw.includes('credential') || raw.includes('password') || raw.includes('email')) {
      return lang === 'vi' ? 'Email hoặc mật khẩu chưa chính xác.' : 'Invalid email or password.'
    }
    return lang === 'vi' ? 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn.' : 'Session is invalid or expired.'
  }
  if (apiErr.status === 409) {
    return lang === 'vi' ? 'Email này đã được đăng ký tài khoản.' : 'This email is already registered.'
  }
  if (apiErr.status === 400) {
    return apiErr.message || (lang === 'vi' ? 'Dữ liệu gửi lên chưa hợp lệ.' : 'Invalid request data.')
  }
  return apiErr.message || (lang === 'vi' ? 'Đã xảy ra lỗi máy chủ.' : 'Server error occurred.')
}

export interface ReceiptOcrItemApi {
  originalName: string
  translatedName: string
  quantity: number
  unitPriceMinor: number
  lineTotalMinor: number
}

export interface ReceiptOcrApiResponse {
  merchantName: string | null
  currencyCode: string
  totalAmountMinor: number | null
  transactionDate: string | null
  detectedLanguage: string | null
  suggestedCategoryName: string | null
  items: ReceiptOcrItemApi[]
  modelUsed: string
}

export const pocketBuddyApi = {
  async login(email: string, password: string): Promise<AuthSession> {
    try {
      const { data } = await http.post<AuthSession>('/api/auth/login', {
        email: email.trim(),
        password,
        deviceName: getDeviceName(),
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },

  async register(params: {
    email: string
    password: string
    displayName?: string
    baseCurrency: string
    cycleStartDay: number
  }): Promise<AuthSession> {
    try {
      const { data } = await http.post<AuthSession>('/api/auth/register', {
        email: params.email.trim(),
        password: params.password,
        displayName: params.displayName?.trim() || undefined,
        baseCurrency: params.baseCurrency,
        cycleStartDay: params.cycleStartDay,
        deviceName: getDeviceName(),
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },

  async loginWithGoogle(idToken: string): Promise<AuthSession> {
    try {
      const { data } = await http.post<AuthSession>('/api/auth/google', {
        idToken,
        deviceName: getDeviceName(),
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },

  async loginWithFacebook(accessToken: string): Promise<AuthSession> {
    try {
      const { data } = await http.post<AuthSession>('/api/auth/facebook', {
        accessToken,
        deviceName: getDeviceName(),
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },

  async refresh(refreshToken: string): Promise<AuthSession> {
    try {
      const { data } = await http.post<AuthSession>('/api/auth/refresh', {
        refreshToken,
        deviceName: getDeviceName(),
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },

  async logout(accessToken: string, refreshToken: string): Promise<void> {
    try {
      await http.post(
        '/api/auth/logout',
        { refreshToken },
        { headers: { Authorization: `Bearer ${accessToken}` } }
      )
    } catch {
      // Best effort revocation
    }
  },

  async fetchMe(accessToken: string): Promise<UserProfile> {
    try {
      const { data } = await http.get<UserProfile>('/api/auth/me', {
        headers: { Authorization: `Bearer ${accessToken}` },
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },

  async syncPull(accessToken: string, sinceIso?: string | null): Promise<SyncResponsePayload> {
    try {
      const { data } = await http.get<SyncResponsePayload>('/api/sync/pull', {
        params: sinceIso ? { since: sinceIso } : undefined,
        headers: { Authorization: `Bearer ${accessToken}` },
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },

  async syncPushPull(accessToken: string, payload: SyncRequestPayload): Promise<SyncResponsePayload> {
    try {
      const { data } = await http.post<SyncResponsePayload>('/api/sync', payload, {
        headers: { Authorization: `Bearer ${accessToken}` },
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },

  async scanReceipt(
    accessToken: string,
    payload: {
      imageBase64: string
      mimeType: string
      targetLanguage: AppLanguage
      defaultCurrency: string
      categoryNames: string[]
    }
  ): Promise<ReceiptOcrApiResponse> {
    try {
      const { data } = await http.post<ReceiptOcrApiResponse>('/api/ocr/receipt', payload, {
        headers: { Authorization: `Bearer ${accessToken}` },
        timeout: 50_000,
      })
      return data
    } catch (err) {
      throw toApiError(err)
    }
  },
}
