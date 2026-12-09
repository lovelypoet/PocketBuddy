import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import {
  convertMinorAmount,
  DEFAULT_RATES_TO_VND,
  fetchLatestRatesToVnd,
  getCurrencySpec,
  localDateKey,
  normalizeVietnamese,
} from '../domain/currency'
import { parseNoteBulkImport, parseQuickAdd } from '../domain/parsers'
import { createDefaultAccounts, createDefaultCategories, newUuid } from '../domain/seed'
import type {
  Account,
  AccountType,
  AccountWithBalance,
  AppLanguage,
  AuthSession,
  Budget,
  Category,
  CategoryType,
  KeywordRule,
  NoteBulkParseResult,
  QuickAddParseResult,
  SyncChangesPayload,
  SyncRequestPayload,
  Transaction,
  TransactionSource,
  TransactionType,
} from '../domain/types'
import { ApiError, localizeApiError, pocketBuddyApi, type ReceiptOcrApiResponse } from '../services/api'

const STORAGE_KEY = 'pocketbuddy_web_state_v1'

interface PersistedState {
  language: AppLanguage
  hasEnteredApp: boolean
  userName: string
  baseCurrency: string
  cycleStartDay: number
  exchangeRatesToVnd: Record<string, number>
  exchangeRatesUpdatedAtMillis: number
  authSession: AuthSession | null
  localDataOwnerUserId: string | null
  lastCloudSyncIso: string | null
  lastCloudSyncAtMillis: number
  lastCloudSyncLocalMillis: number
  accounts: Account[]
  categories: Category[]
  transactions: Transaction[]
  budgets: Budget[]
  keywordRules: KeywordRule[]
}

export interface SaveTransactionInput {
  id?: string
  type: TransactionType
  amount: number
  currencyCode: string
  accountId: string
  toAccountId?: string | null
  toAmount?: number | null
  categoryId?: string | null
  merchantName?: string | null
  note?: string | null
  transactionTimeMillis: number
  source?: TransactionSource
  items?: Array<{ itemName: string; quantity: number; unitPrice: number; lineTotal: number }>
}

export interface SaveAccountInput {
  id?: string
  name: string
  type: AccountType
  currencyCode: string
  initialBalance: number
  colorHex: number
}

export interface NoteCommitItem {
  type: TransactionType
  amountMinor: number
  currencyCode: string
  accountId: string
  categoryId: string | null
  note: string
  transactionTimeMillis: number
}

interface ToastItem {
  id: number
  message: string
  tone: 'default' | 'error'
}

interface PocketBuddyContextValue {
  language: AppLanguage
  tr: (vi: string, en: string) => string
  setLanguage: (lang: AppLanguage) => void
  hasEnteredApp: boolean
  enterOfflineMode: () => void
  userName: string
  baseCurrency: string
  cycleStartDay: number
  exchangeRatesToVnd: Record<string, number>
  exchangeRatesUpdatedAtMillis: number
  isSyncingRates: boolean
  refreshExchangeRates: (showFeedback?: boolean) => Promise<void>
  authSession: AuthSession | null
  lastCloudSyncAtMillis: number
  isAuthLoading: boolean
  isCloudSyncing: boolean
  authError: string | null
  clearAuthError: () => void
  accounts: Account[]
  accountsWithBalances: AccountWithBalance[]
  categories: Category[]
  transactions: Transaction[]
  budgets: Budget[]
  keywordRules: KeywordRule[]
  toasts: ToastItem[]
  showToast: (message: string, tone?: 'default' | 'error') => void
  dismissToast: (id: number) => void
  loginWithEmail: (email: string, password: string) => Promise<boolean>
  registerWithEmail: (fullName: string, email: string, password: string) => Promise<boolean>
  loginWithGoogleIdToken: (idToken: string) => Promise<boolean>
  loginWithFacebookAccessToken: (accessToken: string) => Promise<boolean>
  logout: () => Promise<void>
  syncCloudNow: (silent?: boolean) => Promise<void>
  parseQuickInput: (text: string, source?: TransactionSource) => QuickAddParseResult
  parseNoteInput: (text: string) => NoteBulkParseResult
  saveTransaction: (input: SaveTransactionInput) => void
  deleteTransaction: (id: string) => void
  saveNoteImportBatch: (items: NoteCommitItem[]) => void
  saveAccount: (input: SaveAccountInput) => string
  createQuickCurrencyWallet: (currencyCode: string) => string
  archiveAccount: (id: string) => void
  reconcileAccount: (accountId: string, targetBalanceMinor: number, mode: 'INITIAL_BALANCE' | 'ADJUSTMENT', note?: string) => void
  saveCategory: (input: { id?: string; name: string; type: CategoryType; iconKey: string; colorHex: number }) => void
  deleteCategory: (id: string) => void
  upsertBudget: (categoryId: string, yearMonth: string, limitAmount: number) => void
  deleteBudget: (id: string) => void
  updateProfile: (displayName: string, baseCurrency: string, cycleStartDay: number) => void
  exportBackupJson: () => string
  importBackupJson: (jsonText: string) => { ok: boolean; count: number; error?: string }
  scanReceiptImage: (imageBase64: string, mimeType: string) => Promise<ReceiptOcrApiResponse>
}

const PocketBuddyContext = createContext<PocketBuddyContextValue | null>(null)

function createInitialState(): PersistedState {
  return {
    language: 'vi',
    hasEnteredApp: false,
    userName: '',
    baseCurrency: 'VND',
    cycleStartDay: 1,
    exchangeRatesToVnd: { ...DEFAULT_RATES_TO_VND },
    exchangeRatesUpdatedAtMillis: 0,
    authSession: null,
    localDataOwnerUserId: null,
    lastCloudSyncIso: null,
    lastCloudSyncAtMillis: 0,
    lastCloudSyncLocalMillis: 0,
    accounts: createDefaultAccounts('VND'),
    categories: createDefaultCategories(),
    transactions: [],
    budgets: [],
    keywordRules: [],
  }
}

function loadState(): PersistedState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return createInitialState()
    const parsed = JSON.parse(raw) as Partial<PersistedState>
    const base = createInitialState()
    return {
      ...base,
      ...parsed,
      exchangeRatesToVnd: { ...DEFAULT_RATES_TO_VND, ...(parsed.exchangeRatesToVnd ?? {}) },
      accounts: parsed.accounts?.length ? parsed.accounts : base.accounts,
      categories: parsed.categories?.length ? parsed.categories : base.categories,
      transactions: parsed.transactions ?? [],
      budgets: parsed.budgets ?? [],
      keywordRules: parsed.keywordRules ?? [],
    }
  } catch {
    return createInitialState()
  }
}

function isFreshEmptyLocalState(st: PersistedState): boolean {
  if (st.transactions.some((t) => !t.isDeleted)) return false
  if (st.budgets.some((b) => !b.isDeleted)) return false
  if (st.categories.some((c) => !c.isDeleted && !c.isDefault)) return false
  const activeAccs = st.accounts.filter((a) => !a.isDeleted && !a.isArchived)
  if (activeAccs.length === 0) return true
  if (activeAccs.length > 1) return false
  const only = activeAccs[0]
  const norm = normalizeVietnamese(only.name)
  return only.initialBalance === 0 && (norm === 'tien mat' || norm === 'cash')
}

function mergeCloudChangesIntoState(
  prev: PersistedState,
  changes: SyncChangesPayload,
  replaceEmptySeededWallets: boolean,
  cleanLocalStampMillis: number
): { next: PersistedState; appliedCount: number } {
  let appliedCount = 0

  // 1. Categories (adopt remote UUID onto matching local default category to avoid duplicates)
  const catMap = new Map(prev.categories.map((c) => [c.id, c]))
  const remappedCatIds = new Map<string, string>()

  for (const remote of changes.categories ?? []) {
    const remoteMs = Date.parse(remote.updatedAt) || cleanLocalStampMillis
    let existing = catMap.get(remote.id)
    if (!existing && remote.isDefault && !remote.isDeleted) {
      const matched = Array.from(catMap.values()).find(
        (local) =>
          local.isDefault &&
          !local.isDeleted &&
          local.type === remote.type &&
          normalizeVietnamese(local.name) === normalizeVietnamese(remote.name)
      )
      if (matched) {
        catMap.delete(matched.id)
        remappedCatIds.set(matched.id, remote.id)
        existing = matched
      }
    }
    if (!existing || remoteMs >= existing.updatedAtMillis || remappedCatIds.size > 0) {
      catMap.set(remote.id, {
        ...remote,
        updatedAtMillis: cleanLocalStampMillis,
      })
      appliedCount++
    }
  }

  // 2. Accounts
  let accList = prev.accounts
  if (replaceEmptySeededWallets && (changes.accounts ?? []).some((a) => !a.isDeleted)) {
    accList = []
  }
  const accMap = new Map(accList.map((a) => [a.id, a]))
  for (const remote of changes.accounts ?? []) {
    const remoteMs = Date.parse(remote.updatedAt) || cleanLocalStampMillis
    const existing = accMap.get(remote.id)
    if (!existing || remoteMs >= existing.updatedAtMillis) {
      accMap.set(remote.id, {
        ...remote,
        updatedAtMillis: cleanLocalStampMillis,
      })
      appliedCount++
    }
  }

  // 3. Transactions
  const txMap = new Map(
    prev.transactions.map((t) => [
      t.id,
      t.categoryId && remappedCatIds.has(t.categoryId)
        ? { ...t, categoryId: remappedCatIds.get(t.categoryId)! }
        : t,
    ])
  )
  for (const remote of changes.transactions ?? []) {
    const remoteMs = Date.parse(remote.updatedAt) || cleanLocalStampMillis
    const existing = txMap.get(remote.id)
    if (!existing || remoteMs >= existing.updatedAtMillis) {
      txMap.set(remote.id, {
        ...remote,
        updatedAtMillis: cleanLocalStampMillis,
        items: (remote.items ?? []).map((it) => ({
          ...it,
          updatedAtMillis: cleanLocalStampMillis,
        })),
      })
      appliedCount++
    }
  }

  // 4. Budgets
  const budgetMap = new Map(
    prev.budgets.map((b) => [
      b.id,
      remappedCatIds.has(b.categoryId) ? { ...b, categoryId: remappedCatIds.get(b.categoryId)! } : b,
    ])
  )
  for (const remote of changes.budgets ?? []) {
    const remoteMs = Date.parse(remote.updatedAt) || cleanLocalStampMillis
    const existing = budgetMap.get(remote.id)
    if (!existing || remoteMs >= existing.updatedAtMillis) {
      budgetMap.set(remote.id, {
        ...remote,
        updatedAtMillis: cleanLocalStampMillis,
      })
      appliedCount++
    }
  }

  // 5. Keyword Rules
  const ruleMap = new Map(
    prev.keywordRules.map((r) => [
      r.id,
      remappedCatIds.has(r.categoryId) ? { ...r, categoryId: remappedCatIds.get(r.categoryId)! } : r,
    ])
  )
  for (const remote of changes.keywordRules ?? []) {
    const remoteMs = Date.parse(remote.updatedAt) || cleanLocalStampMillis
    const existing = ruleMap.get(remote.id)
    if (!existing || remoteMs >= existing.updatedAtMillis) {
      ruleMap.set(remote.id, {
        ...remote,
        updatedAtMillis: cleanLocalStampMillis,
      })
      appliedCount++
    }
  }

  // Ensure at least one active account & default categories exist
  const finalAccounts = Array.from(accMap.values())
  const finalCategories = Array.from(catMap.values())

  return {
    next: {
      ...prev,
      accounts: finalAccounts.length ? finalAccounts : createDefaultAccounts(prev.baseCurrency),
      categories: finalCategories.length ? finalCategories : createDefaultCategories(),
      transactions: Array.from(txMap.values()),
      budgets: Array.from(budgetMap.values()),
      keywordRules: Array.from(ruleMap.values()),
    },
    appliedCount,
  }
}

export function PocketBuddyProvider({ children }: { children: React.ReactNode }) {
  const [state, setState] = useState<PersistedState>(() => loadState())
  const stateRef = useRef(state)
  stateRef.current = state

  const [isAuthLoading, setIsAuthLoading] = useState(false)
  const [isCloudSyncing, setIsCloudSyncing] = useState(false)
  const [authError, setAuthError] = useState<string | null>(null)
  const [isSyncingRates, setIsSyncingRates] = useState(false)
  const [toasts, setToasts] = useState<ToastItem[]>([])

  const syncInFlightRef = useRef(false)
  const pendingBgSyncRef = useRef(false)
  const debounceTimerRef = useRef<number | null>(null)
  const toastIdRef = useRef(1)

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
    } catch {
      // Ignore quota errors in private browsing
    }
  }, [state])

  const tr = useCallback(
    (vi: string, en: string) => (state.language === 'vi' ? vi : en),
    [state.language]
  )

  const showToast = useCallback((message: string, tone: 'default' | 'error' = 'default') => {
    const id = toastIdRef.current++
    setToasts((prev) => [...prev.slice(-2), { id, message, tone }])
    window.setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id))
    }, 3600)
  }, [])

  const dismissToast = useCallback((id: number) => {
    setToasts((prev) => prev.filter((t) => t.id !== id))
  }, [])

  const performCloudSync = useCallback(
    async (silent = false, explicitSession?: AuthSession | null) => {
      const current = stateRef.current
      let activeSession = explicitSession ?? current.authSession
      if (!activeSession) return

      if (syncInFlightRef.current) {
        if (silent) pendingBgSyncRef.current = true
        return
      }
      syncInFlightRef.current = true
      setIsCloudSyncing(true)

      try {
        // Refresh access token if expired or expiring within 30s
        if (activeSession.accessTokenExpiresAtMillis <= Date.now() + 30_000) {
          try {
            const refreshed = await pocketBuddyApi.refresh(activeSession.refreshToken)
            activeSession = refreshed
            setState((prev) => ({ ...prev, authSession: refreshed }))
          } catch (refreshErr) {
            if (refreshErr instanceof ApiError && refreshErr.status === 401) {
              setState((prev) => ({
                ...prev,
                authSession: null,
                lastCloudSyncIso: null,
                lastCloudSyncAtMillis: 0,
                lastCloudSyncLocalMillis: 0,
              }))
              if (!silent) {
                showToast(
                  stateRef.current.language === 'vi'
                    ? 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.'
                    : 'Session expired. Please sign in again.',
                  'error'
                )
              }
              return
            }
          }
        }

        const snap = stateRef.current
        const localSyncStartedAt = Date.now()
        const cleanStamp = localSyncStartedAt - 2000
        const sameUser = snap.localDataOwnerUserId === activeSession.user.id
        const lastSyncIso = sameUser ? snap.lastCloudSyncIso : null
        const lastServerSyncMs = sameUser ? snap.lastCloudSyncAtMillis : 0
        const lastLocalSyncMs = sameUser ? snap.lastCloudSyncLocalMillis : 0

        const makePushIso = (localMs: number) => {
          const safeMs = Math.max(localMs, lastServerSyncMs + 1)
          return new Date(safeMs).toISOString()
        }

        const runRequest = async (token: string) => {
          if (!lastSyncIso && isFreshEmptyLocalState(snap)) {
            return {
              response: await pocketBuddyApi.syncPull(token, null),
              replaceEmptySeeded: true,
            }
          }

          const shouldPush = (updatedAtMillis: number) =>
            !lastSyncIso || updatedAtMillis > lastLocalSyncMs

          const payload: SyncRequestPayload = {
            lastSyncedAt: lastSyncIso,
            profile: lastSyncIso
              ? {
                  displayName: snap.userName || activeSession!.user.displayName || null,
                  baseCurrency: snap.baseCurrency,
                  cycleStartDay: snap.cycleStartDay,
                }
              : null,
            accounts: snap.accounts
              .filter((a) => shouldPush(a.updatedAtMillis))
              .map(({ updatedAtMillis, ...rest }) => ({
                ...rest,
                updatedAt: makePushIso(updatedAtMillis),
              })),
            categories: snap.categories
              .filter((c) => shouldPush(c.updatedAtMillis))
              .map(({ updatedAtMillis, ...rest }) => ({
                ...rest,
                updatedAt: makePushIso(updatedAtMillis),
              })),
            transactions: snap.transactions
              .filter((t) => shouldPush(t.updatedAtMillis))
              .map(({ updatedAtMillis, items, ...rest }) => ({
                ...rest,
                updatedAt: makePushIso(updatedAtMillis),
                items: items.map(({ updatedAtMillis: ims, ...it }) => ({
                  ...it,
                  updatedAt: makePushIso(ims),
                })),
              })),
            budgets: snap.budgets
              .filter((b) => shouldPush(b.updatedAtMillis))
              .map(({ updatedAtMillis, ...rest }) => ({
                ...rest,
                updatedAt: makePushIso(updatedAtMillis),
              })),
            keywordRules: snap.keywordRules
              .filter((k) => shouldPush(k.updatedAtMillis))
              .map(({ updatedAtMillis, ...rest }) => ({
                ...rest,
                updatedAt: makePushIso(updatedAtMillis),
              })),
          }

          return {
            response: await pocketBuddyApi.syncPushPull(token, payload),
            replaceEmptySeeded: false,
          }
        }

        let syncOutcome: { response: Awaited<ReturnType<typeof pocketBuddyApi.syncPull>>; replaceEmptySeeded: boolean }
        try {
          syncOutcome = await runRequest(activeSession.accessToken)
        } catch (err) {
          if (err instanceof ApiError && err.status === 401) {
            const refreshed = await pocketBuddyApi.refresh(activeSession.refreshToken)
            activeSession = refreshed
            setState((prev) => ({ ...prev, authSession: refreshed }))
            syncOutcome = await runRequest(refreshed.accessToken)
          } else {
            throw err
          }
        }

        const { response, replaceEmptySeeded } = syncOutcome
        const serverMs = Date.parse(response.serverTimestamp) || Date.now()
        let appliedTotal = 0

        setState((prev) => {
          const merged = mergeCloudChangesIntoState(prev, response.changes, replaceEmptySeeded, cleanStamp)
          appliedTotal = merged.appliedCount
          const nextProfile = response.profile
          return {
            ...merged.next,
            authSession: activeSession ? { ...activeSession, user: nextProfile } : prev.authSession,
            userName: nextProfile.displayName || prev.userName,
            baseCurrency: getCurrencySpec(nextProfile.baseCurrency).code,
            cycleStartDay: Math.min(28, Math.max(1, nextProfile.cycleStartDay || 1)),
            localDataOwnerUserId: nextProfile.id,
            lastCloudSyncIso: response.serverTimestamp,
            lastCloudSyncAtMillis: serverMs,
            lastCloudSyncLocalMillis: localSyncStartedAt,
          }
        })

        if (!silent || appliedTotal > 0) {
          const lang = stateRef.current.language
          const pushed = response.summary?.acceptedCount ?? 0
          const msg =
            appliedTotal > 0 && pushed > 0
              ? lang === 'vi'
                ? `Đã đồng bộ xong (tải về ${appliedTotal}, đẩy lên ${pushed})`
                : `Synced (${appliedTotal} pulled, ${pushed} pushed)`
              : appliedTotal > 0
                ? lang === 'vi'
                  ? `Đã cập nhật ${appliedTotal} mục từ Cloud`
                  : `Pulled ${appliedTotal} updates from Cloud`
                : pushed > 0
                  ? lang === 'vi'
                    ? `Đã lưu ${pushed} thay đổi lên Cloud`
                    : `Backed up ${pushed} changes to Cloud`
                  : lang === 'vi'
                    ? 'Dữ liệu đã đồng bộ mới nhất'
                    : 'Everything is up to date'
          showToast(msg)
        }
      } catch (err) {
        if (!silent) {
          showToast(localizeApiError(err, stateRef.current.language), 'error')
        }
      } finally {
        syncInFlightRef.current = false
        setIsCloudSyncing(false)
        if (pendingBgSyncRef.current) {
          pendingBgSyncRef.current = false
          window.setTimeout(() => {
            void performCloudSync(true)
          }, 500)
        }
      }
    },
    [showToast]
  )

  const scheduleBackgroundSync = useCallback(
    (delayMs = 1200) => {
      if (!stateRef.current.authSession) return
      if (debounceTimerRef.current) window.clearTimeout(debounceTimerRef.current)
      debounceTimerRef.current = window.setTimeout(() => {
        void performCloudSync(true)
      }, delayMs)
    },
    [performCloudSync]
  )

  const refreshExchangeRates = useCallback(
    async (showFeedback = false) => {
      if (isSyncingRates) return
      setIsSyncingRates(true)
      const fetched = await fetchLatestRatesToVnd()
      setIsSyncingRates(false)
      if (fetched) {
        setState((prev) => ({
          ...prev,
          exchangeRatesToVnd: { ...prev.exchangeRatesToVnd, ...fetched },
          exchangeRatesUpdatedAtMillis: Date.now(),
        }))
        if (showFeedback) {
          showToast(
            stateRef.current.language === 'vi'
              ? `Đã cập nhật tỷ giá (1 EUR = ${Math.round(fetched.EUR ?? 27500).toLocaleString('vi-VN')}đ)`
              : `Rates updated (1 EUR = ${Math.round(fetched.EUR ?? 27500).toLocaleString('en-US')} VND)`
          )
        }
      } else if (showFeedback) {
        showToast(
          stateRef.current.language === 'vi'
            ? 'Chưa tải được tỷ giá, đang dùng tỷ giá lưu sẵn'
            : 'Could not refresh rates, using offline rates',
          'error'
        )
      }
    },
    [isSyncingRates, showToast]
  )

  // Auto-sync on mount (if signed in) and refresh stale exchange rates (>24h)
  useEffect(() => {
    const st = stateRef.current
    if (Date.now() - st.exchangeRatesUpdatedAtMillis > 24 * 60 * 60 * 1000) {
      void refreshExchangeRates(false)
    }
    if (st.authSession) {
      void performCloudSync(true, st.authSession)
    }
    const handleOnline = () => {
      if (stateRef.current.authSession) void performCloudSync(true)
    }
    window.addEventListener('online', handleOnline)
    return () => window.removeEventListener('online', handleOnline)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const finishAuthSession = useCallback(
    async (session: AuthSession, welcomeMsg: string) => {
      const prevOwner = stateRef.current.localDataOwnerUserId
      const switchingUsers = prevOwner !== null && prevOwner !== session.user.id
      const baseCurrency = getCurrencySpec(session.user.baseCurrency).code

      setState((prev) => ({
        ...(switchingUsers
          ? {
              ...prev,
              accounts: createDefaultAccounts(baseCurrency),
              categories: createDefaultCategories(),
              transactions: [],
              budgets: [],
              keywordRules: [],
              lastCloudSyncIso: null,
              lastCloudSyncAtMillis: 0,
              lastCloudSyncLocalMillis: 0,
            }
          : prev),
        authSession: session,
        hasEnteredApp: true,
        localDataOwnerUserId: session.user.id,
        userName: session.user.displayName || prev.userName,
        baseCurrency,
        cycleStartDay: Math.min(28, Math.max(1, session.user.cycleStartDay || 1)),
      }))

      // Wait a tick for stateRef to reflect clean seed before pulling cloud data
      await new Promise((r) => window.setTimeout(r, 30))
      await performCloudSync(true, session)
      showToast(welcomeMsg)
    },
    [performCloudSync, showToast]
  )

  const loginWithEmail = useCallback(
    async (email: string, password: string): Promise<boolean> => {
      setIsAuthLoading(true)
      setAuthError(null)
      try {
        const session = await pocketBuddyApi.login(email, password)
        const display = session.user.displayName || session.user.email
        await finishAuthSession(
          session,
          stateRef.current.language === 'vi' ? `Chào mừng trở lại, ${display}!` : `Welcome back, ${display}!`
        )
        return true
      } catch (err) {
        setAuthError(localizeApiError(err, stateRef.current.language))
        return false
      } finally {
        setIsAuthLoading(false)
      }
    },
    [finishAuthSession]
  )

  const registerWithEmail = useCallback(
    async (fullName: string, email: string, password: string): Promise<boolean> => {
      setIsAuthLoading(true)
      setAuthError(null)
      try {
        const session = await pocketBuddyApi.register({
          email,
          password,
          displayName: fullName,
          baseCurrency: stateRef.current.baseCurrency,
          cycleStartDay: stateRef.current.cycleStartDay,
        })
        const display = session.user.displayName || session.user.email
        await finishAuthSession(
          session,
          stateRef.current.language === 'vi' ? `Đã tạo tài khoản thành công, chào ${display}!` : `Account created, welcome ${display}!`
        )
        return true
      } catch (err) {
        setAuthError(localizeApiError(err, stateRef.current.language))
        return false
      } finally {
        setIsAuthLoading(false)
      }
    },
    [finishAuthSession]
  )

  const loginWithGoogleIdToken = useCallback(
    async (idToken: string): Promise<boolean> => {
      setIsAuthLoading(true)
      setAuthError(null)
      try {
        const session = await pocketBuddyApi.loginWithGoogle(idToken)
        const display = session.user.displayName || session.user.email
        await finishAuthSession(
          session,
          stateRef.current.language === 'vi' ? `Chào mừng, ${display}!` : `Welcome, ${display}!`
        )
        return true
      } catch (err) {
        setAuthError(localizeApiError(err, stateRef.current.language))
        return false
      } finally {
        setIsAuthLoading(false)
      }
    },
    [finishAuthSession]
  )

  const loginWithFacebookAccessToken = useCallback(
    async (accessToken: string): Promise<boolean> => {
      setIsAuthLoading(true)
      setAuthError(null)
      try {
        const session = await pocketBuddyApi.loginWithFacebook(accessToken)
        const display = session.user.displayName || session.user.email
        await finishAuthSession(
          session,
          stateRef.current.language === 'vi' ? `Chào mừng, ${display}!` : `Welcome, ${display}!`
        )
        return true
      } catch (err) {
        setAuthError(localizeApiError(err, stateRef.current.language))
        return false
      } finally {
        setIsAuthLoading(false)
      }
    },
    [finishAuthSession]
  )

  const logout = useCallback(async () => {
    const session = stateRef.current.authSession
    if (debounceTimerRef.current) window.clearTimeout(debounceTimerRef.current)
    setIsAuthLoading(true)
    if (session) {
      await pocketBuddyApi.logout(session.accessToken, session.refreshToken)
    }
    setState((prev) => ({
      ...prev,
      authSession: null,
      lastCloudSyncIso: null,
      lastCloudSyncAtMillis: 0,
      lastCloudSyncLocalMillis: 0,
    }))
    setIsAuthLoading(false)
    showToast(stateRef.current.language === 'vi' ? 'Đã đăng xuất tài khoản' : 'Signed out')
  }, [showToast])

  const activeAccounts = useMemo(
    () => state.accounts.filter((a) => !a.isDeleted && !a.isArchived),
    [state.accounts]
  )

  const activeCategories = useMemo(
    () => state.categories.filter((c) => !c.isDeleted).sort((a, b) => a.sortOrder - b.sortOrder),
    [state.categories]
  )

  const activeTransactions = useMemo(
    () =>
      state.transactions
        .filter((t) => !t.isDeleted)
        .sort((a, b) => b.transactionTimeMillis - a.transactionTimeMillis),
    [state.transactions]
  )

  const activeBudgets = useMemo(
    () => state.budgets.filter((b) => !b.isDeleted),
    [state.budgets]
  )

  const activeRules = useMemo(
    () => state.keywordRules.filter((r) => !r.isDeleted),
    [state.keywordRules]
  )

  const accountsWithBalances = useMemo<AccountWithBalance[]>(() => {
    const deltas = new Map<string, number>()
    for (const tx of activeTransactions) {
      if (tx.type === 'EXPENSE') {
        deltas.set(tx.accountId, (deltas.get(tx.accountId) ?? 0) - tx.amount)
      } else if (tx.type === 'INCOME') {
        deltas.set(tx.accountId, (deltas.get(tx.accountId) ?? 0) + tx.amount)
      } else if (tx.type === 'TRANSFER') {
        deltas.set(tx.accountId, (deltas.get(tx.accountId) ?? 0) - tx.amount)
        if (tx.toAccountId) {
          const credit = tx.toAmount ?? tx.amount
          deltas.set(tx.toAccountId, (deltas.get(tx.toAccountId) ?? 0) + credit)
        }
      }
    }
    return activeAccounts.map((acc) => ({
      account: acc,
      currentBalance: acc.initialBalance + (deltas.get(acc.id) ?? 0),
    }))
  }, [activeAccounts, activeTransactions])

  const saveTransaction = useCallback(
    (input: SaveTransactionInput) => {
      const now = Date.now()
      const iso = new Date(now).toISOString()
      setState((prev) => {
        const existing = input.id ? prev.transactions.find((t) => t.id === input.id) : undefined
        const tx: Transaction = {
          id: existing?.id ?? newUuid(),
          type: input.type,
          amount: Math.max(1, Math.round(input.amount)),
          currencyCode: input.currencyCode,
          accountId: input.accountId,
          toAccountId: input.type === 'TRANSFER' ? input.toAccountId ?? null : null,
          toAmount: input.type === 'TRANSFER' ? input.toAmount ?? null : null,
          categoryId: input.type === 'TRANSFER' ? null : input.categoryId ?? null,
          merchantName: input.type === 'TRANSFER' ? null : input.merchantName?.trim() || null,
          note: input.note?.trim() || null,
          transactionTimeMillis: input.transactionTimeMillis,
          source: input.source ?? existing?.source ?? 'MANUAL',
          createdAt: existing?.createdAt ?? now,
          updatedAt: iso,
          updatedAtMillis: now,
          isDeleted: false,
          items: input.items
            ? input.items.map((it) => ({
                id: newUuid(),
                itemName: it.itemName,
                quantity: it.quantity,
                unitPrice: it.unitPrice,
                lineTotal: it.lineTotal,
                updatedAt: iso,
                updatedAtMillis: now,
                isDeleted: false,
              }))
            : existing?.items ?? [],
        }
        const nextList = existing
          ? prev.transactions.map((t) => (t.id === existing.id ? tx : t))
          : [tx, ...prev.transactions]
        return { ...prev, transactions: nextList }
      })
      showToast(
        input.id
          ? stateRef.current.language === 'vi'
            ? 'Đã cập nhật giao dịch'
            : 'Transaction updated'
          : stateRef.current.language === 'vi'
            ? 'Đã thêm giao dịch'
            : 'Transaction added'
      )
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const deleteTransaction = useCallback(
    (id: string) => {
      const now = Date.now()
      const iso = new Date(now).toISOString()
      setState((prev) => ({
        ...prev,
        transactions: prev.transactions.map((t) =>
          t.id === id ? { ...t, isDeleted: true, updatedAt: iso, updatedAtMillis: now } : t
        ),
      }))
      showToast(stateRef.current.language === 'vi' ? 'Đã xóa giao dịch' : 'Transaction deleted')
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const saveNoteImportBatch = useCallback(
    (items: NoteCommitItem[]) => {
      if (!items.length) return
      const now = Date.now()
      const iso = new Date(now).toISOString()
      setState((prev) => {
        const accMap = new Map(prev.accounts.map((a) => [a.id, a]))
        const fallbackAcc = prev.accounts.find((a) => !a.isDeleted && !a.isArchived)
        if (!fallbackAcc) return prev
        const created: Transaction[] = items.map((item) => {
          const targetAcc = accMap.get(item.accountId) ?? fallbackAcc
          const amountInWalletCurrency =
            item.currencyCode.toUpperCase() === targetAcc.currencyCode.toUpperCase()
              ? item.amountMinor
              : convertMinorAmount(item.amountMinor, item.currencyCode, targetAcc.currencyCode, prev.exchangeRatesToVnd)
          return {
            id: newUuid(),
            type: item.type,
            amount: Math.max(1, amountInWalletCurrency),
            currencyCode: targetAcc.currencyCode,
            accountId: targetAcc.id,
            toAccountId: null,
            toAmount: null,
            categoryId: item.categoryId,
            merchantName: null,
            note: item.note.trim() || null,
            transactionTimeMillis: item.transactionTimeMillis,
            source: 'QUICK_TEXT',
            createdAt: now,
            updatedAt: iso,
            updatedAtMillis: now,
            isDeleted: false,
            items: [],
          }
        })
        return { ...prev, transactions: [...created, ...prev.transactions] }
      })
      showToast(
        stateRef.current.language === 'vi'
          ? `Đã nhập ${items.length} giao dịch từ ghi chú`
          : `Imported ${items.length} transactions from note`
      )
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const saveAccount = useCallback(
    (input: SaveAccountInput): string => {
      const now = Date.now()
      const iso = new Date(now).toISOString()
      const id = input.id ?? newUuid()
      const iconKey =
        input.type === 'CASH'
          ? 'payments'
          : input.type === 'BANK'
            ? 'account_balance'
            : input.type === 'E_WALLET'
              ? 'account_balance_wallet'
              : 'credit_card'
      setState((prev) => {
        const existing = prev.accounts.find((a) => a.id === id)
        const acc: Account = {
          id,
          name: input.name.trim(),
          type: input.type,
          initialBalance: Math.round(input.initialBalance),
          currencyCode: getCurrencySpec(input.currencyCode).code,
          iconKey,
          colorHex: input.colorHex,
          linkedPackageName: existing?.linkedPackageName ?? null,
          isArchived: false,
          createdAt: existing?.createdAt ?? now,
          updatedAt: iso,
          updatedAtMillis: now,
          isDeleted: false,
        }
        return {
          ...prev,
          accounts: existing
            ? prev.accounts.map((a) => (a.id === id ? acc : a))
            : [...prev.accounts, acc],
        }
      })
      showToast(
        input.id
          ? stateRef.current.language === 'vi'
            ? `Đã cập nhật ví ${input.name.trim()}`
            : `Updated wallet ${input.name.trim()}`
          : stateRef.current.language === 'vi'
            ? `Đã thêm ví ${input.name.trim()}`
            : `Added wallet ${input.name.trim()}`
      )
      scheduleBackgroundSync()
      return id
    },
    [scheduleBackgroundSync, showToast]
  )

  const createQuickCurrencyWallet = useCallback(
    (currencyCode: string): string => {
      const code = getCurrencySpec(currencyCode).code
      const name = stateRef.current.language === 'vi' ? `Ví ${code}` : `${code} Wallet`
      return saveAccount({
        name,
        type: 'BANK',
        currencyCode: code,
        initialBalance: 0,
        colorHex: 0xff1565c0,
      })
    },
    [saveAccount]
  )

  const archiveAccount = useCallback(
    (id: string) => {
      const now = Date.now()
      const iso = new Date(now).toISOString()
      setState((prev) => ({
        ...prev,
        accounts: prev.accounts.map((a) =>
          a.id === id ? { ...a, isArchived: true, updatedAt: iso, updatedAtMillis: now } : a
        ),
      }))
      showToast(stateRef.current.language === 'vi' ? 'Đã lưu trữ ví' : 'Wallet archived')
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const reconcileAccount = useCallback(
    (accountId: string, targetBalanceMinor: number, mode: 'INITIAL_BALANCE' | 'ADJUSTMENT', note?: string) => {
      const currentItem = accountsWithBalances.find((a) => a.account.id === accountId)
      if (!currentItem) return
      const delta = Math.round(targetBalanceMinor) - currentItem.currentBalance
      if (delta === 0) {
        showToast(stateRef.current.language === 'vi' ? 'Số dư ví đã khớp' : 'Wallet balance already matches')
        return
      }
      const now = Date.now()
      const iso = new Date(now).toISOString()
      if (mode === 'INITIAL_BALANCE') {
        setState((prev) => ({
          ...prev,
          accounts: prev.accounts.map((a) =>
            a.id === accountId
              ? { ...a, initialBalance: a.initialBalance + delta, updatedAt: iso, updatedAtMillis: now }
              : a
          ),
        }))
      } else {
        const adjType: TransactionType = delta > 0 ? 'INCOME' : 'EXPENSE'
        const fallbackCat = activeCategories.filter((c) => c.type === adjType).slice(-1)[0] ?? null
        saveTransaction({
          type: adjType,
          amount: Math.abs(delta),
          currencyCode: currentItem.account.currencyCode,
          accountId,
          categoryId: fallbackCat?.id ?? null,
          note: note?.trim() || (stateRef.current.language === 'vi' ? 'Đối soát số dư ví' : 'Balance reconciliation'),
          transactionTimeMillis: now,
          source: 'MANUAL',
        })
        return
      }
      showToast(stateRef.current.language === 'vi' ? 'Đã đối soát số dư ví' : 'Wallet reconciled')
      scheduleBackgroundSync()
    },
    [accountsWithBalances, activeCategories, saveTransaction, scheduleBackgroundSync, showToast]
  )

  const saveCategory = useCallback(
    (input: { id?: string; name: string; type: CategoryType; iconKey: string; colorHex: number }) => {
      const trimmed = input.name.trim()
      if (!trimmed) return
      const now = Date.now()
      const iso = new Date(now).toISOString()
      const id = input.id ?? newUuid()
      setState((prev) => {
        const existing = prev.categories.find((c) => c.id === id)
        const cat: Category = {
          id,
          name: trimmed,
          type: input.type,
          iconKey: input.iconKey,
          colorHex: input.colorHex,
          isDefault: existing?.isDefault ?? false,
          sortOrder: existing?.sortOrder ?? prev.categories.length + 1,
          updatedAt: iso,
          updatedAtMillis: now,
          isDeleted: false,
        }
        return {
          ...prev,
          categories: existing
            ? prev.categories.map((c) => (c.id === id ? cat : c))
            : [...prev.categories, cat],
        }
      })
      showToast(
        stateRef.current.language === 'vi' ? `Đã lưu danh mục "${trimmed}"` : `Saved category "${trimmed}"`
      )
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const deleteCategory = useCallback(
    (id: string) => {
      const now = Date.now()
      const iso = new Date(now).toISOString()
      setState((prev) => ({
        ...prev,
        categories: prev.categories.map((c) =>
          c.id === id ? { ...c, isDeleted: true, updatedAt: iso, updatedAtMillis: now } : c
        ),
      }))
      showToast(stateRef.current.language === 'vi' ? 'Đã xóa danh mục' : 'Category deleted')
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const upsertBudget = useCallback(
    (categoryId: string, yearMonth: string, limitAmount: number) => {
      if (limitAmount <= 0) return
      const now = Date.now()
      const iso = new Date(now).toISOString()
      setState((prev) => {
        const existing = prev.budgets.find((b) => b.categoryId === categoryId && b.yearMonth === yearMonth)
        const budget: Budget = {
          id: existing?.id ?? newUuid(),
          categoryId,
          yearMonth,
          limitAmount: Math.round(limitAmount),
          updatedAt: iso,
          updatedAtMillis: now,
          isDeleted: false,
        }
        return {
          ...prev,
          budgets: existing
            ? prev.budgets.map((b) => (b.id === existing.id ? budget : b))
            : [...prev.budgets, budget],
        }
      })
      showToast(stateRef.current.language === 'vi' ? 'Đã lưu ngân sách tháng' : 'Monthly budget saved')
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const deleteBudget = useCallback(
    (id: string) => {
      const now = Date.now()
      const iso = new Date(now).toISOString()
      setState((prev) => ({
        ...prev,
        budgets: prev.budgets.map((b) =>
          b.id === id ? { ...b, isDeleted: true, updatedAt: iso, updatedAtMillis: now } : b
        ),
      }))
      showToast(stateRef.current.language === 'vi' ? 'Đã xóa ngân sách' : 'Budget deleted')
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const updateProfile = useCallback(
    (displayName: string, baseCurrency: string, cycleStartDay: number) => {
      const code = getCurrencySpec(baseCurrency).code
      const day = Math.min(28, Math.max(1, Math.round(cycleStartDay)))
      setState((prev) => ({
        ...prev,
        userName: displayName.trim().slice(0, 32),
        baseCurrency: code,
        cycleStartDay: day,
      }))
      showToast(stateRef.current.language === 'vi' ? 'Đã lưu thiết lập cá nhân' : 'Profile settings saved')
      scheduleBackgroundSync()
    },
    [scheduleBackgroundSync, showToast]
  )

  const exportBackupJson = useCallback(() => {
    const st = stateRef.current
    return JSON.stringify(
      {
        version: 1,
        exportedAt: new Date().toISOString(),
        baseCurrency: st.baseCurrency,
        accounts: st.accounts.filter((a) => !a.isDeleted),
        categories: st.categories.filter((c) => !c.isDeleted),
        transactions: st.transactions.filter((t) => !t.isDeleted),
        budgets: st.budgets.filter((b) => !b.isDeleted),
        keywordRules: st.keywordRules.filter((k) => !k.isDeleted),
      },
      null,
      2
    )
  }, [])

  const importBackupJson = useCallback(
    (jsonText: string): { ok: boolean; count: number; error?: string } => {
      try {
        const parsed = JSON.parse(jsonText) as Partial<PersistedState>
        if (!Array.isArray(parsed.accounts) || !Array.isArray(parsed.transactions)) {
          return { ok: false, count: 0, error: 'Invalid backup format' }
        }
        const now = Date.now()
        const iso = new Date(now).toISOString()
        setState((prev) => ({
          ...prev,
          accounts: (parsed.accounts ?? []).map((a) => ({ ...a, updatedAt: iso, updatedAtMillis: now, isDeleted: false })),
          categories: parsed.categories?.length
            ? parsed.categories.map((c) => ({ ...c, updatedAt: iso, updatedAtMillis: now, isDeleted: false }))
            : prev.categories,
          transactions: (parsed.transactions ?? []).map((t) => ({
            ...t,
            updatedAt: iso,
            updatedAtMillis: now,
            isDeleted: false,
            items: t.items ?? [],
          })),
          budgets: (parsed.budgets ?? []).map((b) => ({ ...b, updatedAt: iso, updatedAtMillis: now, isDeleted: false })),
        }))
        scheduleBackgroundSync()
        return { ok: true, count: parsed.transactions.length }
      } catch (e) {
        return { ok: false, count: 0, error: e instanceof Error ? e.message : 'Invalid JSON' }
      }
    },
    [scheduleBackgroundSync]
  )

  const parseQuickInput = useCallback(
    (text: string, source: TransactionSource = 'QUICK_TEXT') =>
      parseQuickAdd(text, activeCategories, activeAccounts, activeRules, source),
    [activeCategories, activeAccounts, activeRules]
  )

  const parseNoteInput = useCallback(
    (text: string) =>
      parseNoteBulkImport(text, activeCategories, activeAccounts, activeRules, activeTransactions, state.baseCurrency),
    [activeCategories, activeAccounts, activeRules, activeTransactions, state.baseCurrency]
  )

  const scanReceiptImage = useCallback(
    async (imageBase64: string, mimeType: string): Promise<ReceiptOcrApiResponse> => {
      let session = stateRef.current.authSession
      if (!session) {
        throw new Error(
          stateRef.current.language === 'vi'
            ? 'Vui lòng đăng nhập tài khoản để dùng Quét hóa đơn AI đa ngôn ngữ.'
            : 'Please sign in to use AI multilingual receipt scanning.'
        )
      }
      if (session.accessTokenExpiresAtMillis <= Date.now() + 30_000) {
        const refreshed = await pocketBuddyApi.refresh(session.refreshToken)
        session = refreshed
        setState((prev) => ({ ...prev, authSession: refreshed }))
      }
      const expenseCatNames = stateRef.current.categories
        .filter((c) => !c.isDeleted && c.type === 'EXPENSE')
        .map((c) => c.name)
      const payload = {
        imageBase64,
        mimeType,
        targetLanguage: stateRef.current.language,
        defaultCurrency: stateRef.current.baseCurrency,
        categoryNames: expenseCatNames,
      }
      try {
        return await pocketBuddyApi.scanReceipt(session.accessToken, payload)
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) {
          const refreshed = await pocketBuddyApi.refresh(session.refreshToken)
          setState((prev) => ({ ...prev, authSession: refreshed }))
          return await pocketBuddyApi.scanReceipt(refreshed.accessToken, payload)
        }
        if (err instanceof ApiError && err.status === 503 && err.message.includes('GEMINI_NOT_CONFIGURED')) {
          throw new Error(
            stateRef.current.language === 'vi'
              ? 'Máy chủ Render chưa được gắn biến Gemini__ApiKey. Thêm key miễn phí từ Google AI Studio vào Render để bật quét AI!'
              : 'Server is missing Gemini__ApiKey. Add your free Google AI Studio key in Render Environment to enable AI OCR.'
          )
        }
        throw new Error(localizeApiError(err, stateRef.current.language))
      }
    },
    []
  )

  const value: PocketBuddyContextValue = {
    language: state.language,
    tr,
    setLanguage: (lang) => setState((prev) => ({ ...prev, language: lang })),
    hasEnteredApp: state.hasEnteredApp || state.authSession !== null,
    enterOfflineMode: () => setState((prev) => ({ ...prev, hasEnteredApp: true })),
    userName: state.userName,
    baseCurrency: state.baseCurrency,
    cycleStartDay: state.cycleStartDay,
    exchangeRatesToVnd: state.exchangeRatesToVnd,
    exchangeRatesUpdatedAtMillis: state.exchangeRatesUpdatedAtMillis,
    isSyncingRates,
    refreshExchangeRates,
    authSession: state.authSession,
    lastCloudSyncAtMillis: state.lastCloudSyncAtMillis,
    isAuthLoading,
    isCloudSyncing,
    authError,
    clearAuthError: () => setAuthError(null),
    accounts: activeAccounts,
    accountsWithBalances,
    categories: activeCategories,
    transactions: activeTransactions,
    budgets: activeBudgets,
    keywordRules: activeRules,
    toasts,
    showToast,
    dismissToast,
    loginWithEmail,
    registerWithEmail,
    loginWithGoogleIdToken,
    loginWithFacebookAccessToken,
    logout,
    syncCloudNow: (silent = false) => performCloudSync(silent),
    parseQuickInput,
    parseNoteInput,
    saveTransaction,
    deleteTransaction,
    saveNoteImportBatch,
    saveAccount,
    createQuickCurrencyWallet,
    archiveAccount,
    reconcileAccount,
    saveCategory,
    deleteCategory,
    upsertBudget,
    deleteBudget,
    updateProfile,
    exportBackupJson,
    importBackupJson,
    scanReceiptImage,
  }

  return <PocketBuddyContext.Provider value={value}>{children}</PocketBuddyContext.Provider>
}

export function usePocketBuddy(): PocketBuddyContextValue {
  const ctx = useContext(PocketBuddyContext)
  if (!ctx) throw new Error('usePocketBuddy must be used within PocketBuddyProvider')
  return ctx
}

export { localDateKey }
