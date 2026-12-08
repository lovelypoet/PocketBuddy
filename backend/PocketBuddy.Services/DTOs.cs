using System.ComponentModel.DataAnnotations;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Domain.Enums;

namespace PocketBuddy.Services;

// =========================
// Account DTOs
// =========================

public sealed record AccountDto(
    Guid Id,
    string Name,
    AccountType Type,
    long InitialBalance,
    string CurrencyCode,
    string IconKey,
    long ColorHex,
    string? LinkedPackageName,
    bool IsArchived,
    long CreatedAt,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record CreateAccountRequest(
    Guid? Id,
    [Required, MaxLength(100)] string Name,
    AccountType Type,
    long InitialBalance = 0L,
    [Required, MaxLength(10)] string CurrencyCode = "VND",
    [Required, MaxLength(50)] string IconKey = "wallet",
    long ColorHex = 0xFF263D35,
    [MaxLength(200)] string? LinkedPackageName = null);

public sealed record UpdateAccountRequest(
    [Required, MaxLength(100)] string Name,
    AccountType Type,
    long InitialBalance,
    [Required, MaxLength(10)] string CurrencyCode,
    [Required, MaxLength(50)] string IconKey,
    long ColorHex,
    [MaxLength(200)] string? LinkedPackageName,
    bool IsArchived);

// =========================
// Category DTOs
// =========================

public sealed record CategoryDto(
    Guid Id,
    string Name,
    CategoryType Type,
    string IconKey,
    long ColorHex,
    bool IsDefault,
    int SortOrder,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record CreateCategoryRequest(
    Guid? Id,
    [Required, MaxLength(100)] string Name,
    CategoryType Type,
    [Required, MaxLength(50)] string IconKey = "category",
    long ColorHex = 0xFF263D35,
    bool IsDefault = false,
    int SortOrder = 0);

public sealed record UpdateCategoryRequest(
    [Required, MaxLength(100)] string Name,
    CategoryType Type,
    [Required, MaxLength(50)] string IconKey,
    long ColorHex,
    bool IsDefault,
    int SortOrder);

// =========================
// Transaction & Item DTOs
// =========================

public sealed record TransactionItemDto(
    Guid Id,
    Guid TransactionId,
    string ItemName,
    double Quantity,
    long UnitPrice,
    long LineTotal,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record TransactionItemRequest(
    Guid? Id,
    [Required, MaxLength(200)] string ItemName,
    [Range(double.Epsilon, double.MaxValue)] double Quantity,
    [Range(0, long.MaxValue)] long UnitPrice,
    [Range(0, long.MaxValue)] long LineTotal);

public sealed record TransactionDto(
    Guid Id,
    TransactionType Type,
    long Amount,
    string CurrencyCode,
    Guid AccountId,
    Guid? ToAccountId,
    long? ToAmount,
    Guid? CategoryId,
    string? MerchantName,
    string? Note,
    long TransactionTimeMillis,
    TransactionSource Source,
    long CreatedAt,
    DateTimeOffset UpdatedAt,
    bool IsDeleted,
    IReadOnlyList<TransactionItemDto> Items);

public sealed record CreateTransactionRequest(
    Guid? Id,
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
    TransactionSource Source = TransactionSource.Manual,
    IReadOnlyList<TransactionItemRequest>? Items = null);

public sealed record UpdateTransactionRequest(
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
    IReadOnlyList<TransactionItemRequest>? Items);

// =========================
// Budget DTOs
// =========================

public sealed record BudgetDto(
    Guid Id,
    Guid CategoryId,
    string YearMonth,
    long LimitAmount,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record CreateBudgetRequest(
    Guid? Id,
    Guid CategoryId,
    [Required, RegularExpression(@"^\d{4}-(0[1-9]|1[0-2])$")] string YearMonth,
    [Range(1, long.MaxValue)] long LimitAmount);

public sealed record UpdateBudgetRequest(
    [Range(1, long.MaxValue)] long LimitAmount);

// =========================
// KeywordRule DTOs
// =========================

public sealed record KeywordRuleDto(
    Guid Id,
    string Keyword,
    Guid CategoryId,
    TransactionType Type,
    int UsageCount,
    DateTimeOffset UpdatedAt,
    bool IsDeleted);

public sealed record CreateKeywordRuleRequest(
    Guid? Id,
    [Required, MaxLength(100)] string Keyword,
    Guid CategoryId,
    TransactionType Type,
    [Range(1, int.MaxValue)] int UsageCount = 1);

public sealed record UpdateKeywordRuleRequest(
    [Required, MaxLength(100)] string Keyword,
    Guid CategoryId,
    TransactionType Type,
    [Range(1, int.MaxValue)] int UsageCount);

// =========================
// Entity <-> DTO Mappings
// =========================

public static class EntityDtoMappings
{
    public static AccountDto ToDto(this Account entity) => new(
        entity.Id,
        entity.Name,
        entity.Type,
        entity.InitialBalance,
        entity.CurrencyCode,
        entity.IconKey,
        entity.ColorHex,
        entity.LinkedPackageName,
        entity.IsArchived,
        entity.CreatedAt,
        entity.UpdatedAt,
        entity.IsDeleted);

    public static CategoryDto ToDto(this Category entity) => new(
        entity.Id,
        entity.Name,
        entity.Type,
        entity.IconKey,
        entity.ColorHex,
        entity.IsDefault,
        entity.SortOrder,
        entity.UpdatedAt,
        entity.IsDeleted);

    public static TransactionItemDto ToDto(this TransactionItem entity) => new(
        entity.Id,
        entity.TransactionId,
        entity.ItemName,
        entity.Quantity,
        entity.UnitPrice,
        entity.LineTotal,
        entity.UpdatedAt,
        entity.IsDeleted);

    public static TransactionDto ToDto(this Transaction entity) => new(
        entity.Id,
        entity.Type,
        entity.Amount,
        entity.CurrencyCode,
        entity.AccountId,
        entity.ToAccountId,
        entity.ToAmount,
        entity.CategoryId,
        entity.MerchantName,
        entity.Note,
        entity.TransactionTimeMillis,
        entity.Source,
        entity.CreatedAt,
        entity.UpdatedAt,
        entity.IsDeleted,
        entity.Items.Where(i => !i.IsDeleted).Select(i => i.ToDto()).ToList());

    public static BudgetDto ToDto(this Budget entity) => new(
        entity.Id,
        entity.CategoryId,
        entity.YearMonth,
        entity.LimitAmount,
        entity.UpdatedAt,
        entity.IsDeleted);

    public static KeywordRuleDto ToDto(this KeywordRule entity) => new(
        entity.Id,
        entity.Keyword,
        entity.CategoryId,
        entity.Type,
        entity.UsageCount,
        entity.UpdatedAt,
        entity.IsDeleted);
}
