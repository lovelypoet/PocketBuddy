using System.ComponentModel.DataAnnotations;
using PocketBuddy.Domain.Enums;
using PocketBuddy.Services.Auth;

namespace PocketBuddy.Services.Sync;

public sealed record SyncProfilePayload(
    [MaxLength(100)] string? DisplayName,
    [Required, MaxLength(10)] string BaseCurrency,
    [Range(1, 28)] int CycleStartDay);

public sealed record SyncAccountItem(
    Guid Id,
    [Required, MaxLength(100)] string Name,
    AccountType Type,
    long InitialBalance,
    [Required, MaxLength(10)] string CurrencyCode,
    [Required, MaxLength(50)] string IconKey,
    long ColorHex,
    [MaxLength(200)] string? LinkedPackageName,
    bool IsArchived,
    long CreatedAt,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record SyncCategoryItem(
    Guid Id,
    [Required, MaxLength(100)] string Name,
    CategoryType Type,
    [Required, MaxLength(50)] string IconKey,
    long ColorHex,
    bool IsDefault,
    int SortOrder,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record SyncTransactionLineItem(
    Guid Id,
    [Required, MaxLength(200)] string ItemName,
    [Range(double.Epsilon, double.MaxValue)] double Quantity,
    [Range(0, long.MaxValue)] long UnitPrice,
    [Range(0, long.MaxValue)] long LineTotal,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record SyncTransactionItem(
    Guid Id,
    TransactionType Type,
    [Range(1, long.MaxValue)] long Amount,
    [Required, MaxLength(10)] string CurrencyCode,
    Guid AccountId,
    Guid? ToAccountId,
    [Range(1, long.MaxValue)] long? ToAmount,
    Guid? CategoryId,
    [MaxLength(200)] string? MerchantName,
    [MaxLength(500)] string? Note,
    long TransactionTimeMillis,
    TransactionSource Source,
    long CreatedAt,
    DateTimeOffset UpdatedAt,
    bool IsDeleted,
    IReadOnlyList<SyncTransactionLineItem>? Items = null);

public sealed record SyncBudgetItem(
    Guid Id,
    Guid CategoryId,
    [Required, RegularExpression(@"^\d{4}-(0[1-9]|1[0-2])$")] string YearMonth,
    [Range(1, long.MaxValue)] long LimitAmount,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record SyncKeywordRuleItem(
    Guid Id,
    [Required, MaxLength(100)] string Keyword,
    Guid CategoryId,
    TransactionType Type,
    [Range(1, int.MaxValue)] int UsageCount,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record SyncRequest(
    DateTimeOffset? LastSyncedAt = null,
    SyncProfilePayload? Profile = null,
    IReadOnlyList<SyncAccountItem>? Accounts = null,
    IReadOnlyList<SyncCategoryItem>? Categories = null,
    IReadOnlyList<SyncTransactionItem>? Transactions = null,
    IReadOnlyList<SyncBudgetItem>? Budgets = null,
    IReadOnlyList<SyncKeywordRuleItem>? KeywordRules = null);

public sealed record SyncRejectionDto(
    string EntityType,
    Guid EntityId,
    string Reason);

public sealed record SyncSummaryDto(
    int AcceptedCount,
    int SkippedStaleCount,
    int RejectedCount,
    IReadOnlyList<SyncRejectionDto> Rejections);

public sealed record SyncChangesDto(
    IReadOnlyList<AccountDto> Accounts,
    IReadOnlyList<CategoryDto> Categories,
    IReadOnlyList<TransactionDto> Transactions,
    IReadOnlyList<BudgetDto> Budgets,
    IReadOnlyList<KeywordRuleDto> KeywordRules);

public sealed record SyncResponse(
    DateTimeOffset ServerTimestamp,
    UserProfileDto Profile,
    SyncChangesDto Changes,
    SyncSummaryDto Summary);
