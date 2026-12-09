export type AppLanguage = 'vi' | 'en'

export type AccountType = 'CASH' | 'BANK' | 'E_WALLET' | 'CREDIT_CARD'
export type CategoryType = 'EXPENSE' | 'INCOME'
export type TransactionType = 'EXPENSE' | 'INCOME' | 'TRANSFER'
export type TransactionSource = 'MANUAL' | 'QUICK_TEXT' | 'NOTIFICATION' | 'VOICE' | 'OCR'

export interface UserProfile {
  id: string
  email: string
  displayName: string
  baseCurrency: string
  cycleStartDay: number
}

export interface AuthSession {
  accessToken: string
  refreshToken: string
  accessTokenExpiresAtMillis: number
  refreshTokenExpiresAtMillis: number
  user: UserProfile
}

export interface Account {
  id: string
  name: string
  type: AccountType
  initialBalance: number
  currencyCode: string
  iconKey: string
  colorHex: number
  linkedPackageName: string | null
  isArchived: boolean
  createdAt: number
  updatedAt: string
  updatedAtMillis: number
  isDeleted: boolean
}

export interface AccountWithBalance {
  account: Account
  currentBalance: number
}

export interface Category {
  id: string
  name: string
  type: CategoryType
  iconKey: string
  colorHex: number
  isDefault: boolean
  sortOrder: number
  updatedAt: string
  updatedAtMillis: number
  isDeleted: boolean
}

export interface TransactionLineItem {
  id: string
  itemName: string
  quantity: number
  unitPrice: number
  lineTotal: number
  updatedAt: string
  updatedAtMillis: number
  isDeleted: boolean
}

export interface Transaction {
  id: string
  type: TransactionType
  amount: number
  currencyCode: string
  accountId: string
  toAccountId: string | null
  toAmount: number | null
  categoryId: string | null
  merchantName: string | null
  note: string | null
  transactionTimeMillis: number
  source: TransactionSource
  createdAt: number
  updatedAt: string
  updatedAtMillis: number
  isDeleted: boolean
  items: TransactionLineItem[]
}

export interface Budget {
  id: string
  categoryId: string
  yearMonth: string
  limitAmount: number
  updatedAt: string
  updatedAtMillis: number
  isDeleted: boolean
}

export interface KeywordRule {
  id: string
  keyword: string
  categoryId: string
  type: TransactionType
  usageCount: number
  updatedAt: string
  updatedAtMillis: number
  isDeleted: boolean
}

export interface SyncChangesPayload {
  accounts: Array<Omit<Account, 'updatedAtMillis'>>
  categories: Array<Omit<Category, 'updatedAtMillis'>>
  transactions: Array<Omit<Transaction, 'updatedAtMillis' | 'items'> & {
    items?: Array<Omit<TransactionLineItem, 'updatedAtMillis'>>
  }>
  budgets: Array<Omit<Budget, 'updatedAtMillis'>>
  keywordRules: Array<Omit<KeywordRule, 'updatedAtMillis'>>
}

export interface SyncRequestPayload {
  lastSyncedAt: string | null
  profile: {
    displayName: string | null
    baseCurrency: string
    cycleStartDay: number
  } | null
  accounts: SyncChangesPayload['accounts']
  categories: SyncChangesPayload['categories']
  transactions: SyncChangesPayload['transactions']
  budgets: SyncChangesPayload['budgets']
  keywordRules: SyncChangesPayload['keywordRules']
}

export interface SyncResponsePayload {
  serverTimestamp: string
  profile: UserProfile
  changes: SyncChangesPayload
  summary: {
    acceptedCount: number
    skippedStaleCount: number
    rejectedCount: number
    rejections: Array<{ entityType: string; entityId: string; reason: string }>
  }
}

export interface QuickAddParseResult {
  rawInput: string
  type: TransactionType
  amount: number | null
  currencyCode: string
  note: string
  suggestedCategory: Category | null
  suggestedAccount: Account | null
  suggestedToAccount: Account | null
  transactionTimeMillis: number
  dateLabel: string
  source: TransactionSource
}

export interface NoteImportEntry {
  id: number
  lineNumber: number
  rawLine: string
  dateIso: string
  dateDisplay: string
  transactionTimeMillis: number
  type: TransactionType
  amountMinor: number
  currencyCode: string
  note: string
  suggestedCategory: Category | null
  suggestedAccount: Account | null
  isPossibleDuplicate: boolean
}

export interface NoteSkippedLine {
  lineNumber: number
  rawLine: string
}

export interface NoteBulkParseResult {
  entries: NoteImportEntry[]
  skippedLines: NoteSkippedLine[]
  dominantCurrency: string
  detectedDateCount: number
}
