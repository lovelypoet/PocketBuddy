import { formatMoney, formatTimeHm } from '../domain/currency'
import { localizedCategoryName, localizedWalletName } from '../domain/seed'
import type { Account, AppLanguage, Category, Transaction } from '../domain/types'
import { CategoryIcon } from './CategoryIcon'

export function TransactionRow({
  transaction,
  category,
  account,
  toAccount,
  language,
  onClick,
}: {
  transaction: Transaction
  category: Category | null
  account: Account | null
  toAccount: Account | null
  language: AppLanguage
  onClick: () => void
}) {
  const isTransfer = transaction.type === 'TRANSFER'
  const isIncome = transaction.type === 'INCOME'

  const title =
    transaction.note?.trim() ||
    transaction.merchantName?.trim() ||
    (isTransfer
      ? language === 'vi'
        ? 'Chuyển giữa các ví'
        : 'Wallet transfer'
      : category
        ? localizedCategoryName(category.name, language)
        : language === 'vi'
          ? 'Giao dịch'
          : 'Transaction')

  const walletLabel = account ? localizedWalletName(account.name, language) : ''
  const toWalletLabel = toAccount ? localizedWalletName(toAccount.name, language) : ''
  const subtitleParts = isTransfer
    ? [`${walletLabel} → ${toWalletLabel}`, formatTimeHm(transaction.transactionTimeMillis)]
    : [
        category ? localizedCategoryName(category.name, language) : null,
        walletLabel || null,
        formatTimeHm(transaction.transactionTimeMillis),
      ].filter(Boolean)

  const amountPrefix = isIncome ? '+' : isTransfer ? '' : '-'
  const amountColor = isIncome
    ? 'text-[var(--income)]'
    : isTransfer
      ? 'text-[var(--ink-primary)]'
      : 'text-[var(--expense)]'

  return (
    <button
      type="button"
      onClick={onClick}
      className="pb-interactive w-full flex items-center gap-3.5 py-3.5 px-4 text-left hover:bg-[var(--bg-subtle)]/70 active:bg-[var(--bg-subtle)] focus-visible:outline-2 focus-visible:outline-offset-[-2px] focus-visible:outline-[var(--accent)]"
    >
      <CategoryIcon
        iconKey={isTransfer ? 'transfer' : category?.iconKey}
        colorHex={isTransfer ? 0xff1f4e3d : category?.colorHex}
        size={38}
      />

      <div className="min-w-0 flex-1">
        <div className="pb-body font-semibold text-[var(--ink-primary)] truncate">
          {title}
        </div>
        <div className="pb-sm text-[var(--ink-muted)] truncate">
          {subtitleParts.join(' · ')}
        </div>
      </div>

      <div className={`tnum pb-body font-bold shrink-0 text-right ${amountColor}`}>
        {amountPrefix}
        {formatMoney(transaction.amount, transaction.currencyCode)}
      </div>
    </button>
  )
}
