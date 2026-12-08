using Microsoft.EntityFrameworkCore.Storage.ValueConversion;
using PocketBuddy.Domain.Enums;

namespace PocketBuddy.Repository.Data.Configurations;

internal static class EnumValueConverters
{
    public static readonly ValueConverter<AccountType, string> AccountTypeConverter = new(
        v => ToDb(v),
        v => ParseAccountType(v));

    public static readonly ValueConverter<CategoryType, string> CategoryTypeConverter = new(
        v => ToDb(v),
        v => ParseCategoryType(v));

    public static readonly ValueConverter<TransactionType, string> TransactionTypeConverter = new(
        v => ToDb(v),
        v => ParseTransactionType(v));

    public static readonly ValueConverter<TransactionSource, string> TransactionSourceConverter = new(
        v => ToDb(v),
        v => ParseTransactionSource(v));

    private static string ToDb(AccountType value) => value switch
    {
        AccountType.Cash => "CASH",
        AccountType.Bank => "BANK",
        AccountType.EWallet => "E_WALLET",
        AccountType.CreditCard => "CREDIT_CARD",
        _ => throw new ArgumentOutOfRangeException(nameof(value), value, null)
    };

    private static AccountType ParseAccountType(string value) => value switch
    {
        "CASH" => AccountType.Cash,
        "BANK" => AccountType.Bank,
        "E_WALLET" => AccountType.EWallet,
        "CREDIT_CARD" => AccountType.CreditCard,
        _ => throw new ArgumentOutOfRangeException(nameof(value), value, null)
    };

    private static string ToDb(CategoryType value) => value switch
    {
        CategoryType.Expense => "EXPENSE",
        CategoryType.Income => "INCOME",
        _ => throw new ArgumentOutOfRangeException(nameof(value), value, null)
    };

    private static CategoryType ParseCategoryType(string value) => value switch
    {
        "EXPENSE" => CategoryType.Expense,
        "INCOME" => CategoryType.Income,
        _ => throw new ArgumentOutOfRangeException(nameof(value), value, null)
    };

    private static string ToDb(TransactionType value) => value switch
    {
        TransactionType.Expense => "EXPENSE",
        TransactionType.Income => "INCOME",
        TransactionType.Transfer => "TRANSFER",
        _ => throw new ArgumentOutOfRangeException(nameof(value), value, null)
    };

    private static TransactionType ParseTransactionType(string value) => value switch
    {
        "EXPENSE" => TransactionType.Expense,
        "INCOME" => TransactionType.Income,
        "TRANSFER" => TransactionType.Transfer,
        _ => throw new ArgumentOutOfRangeException(nameof(value), value, null)
    };

    private static string ToDb(TransactionSource value) => value switch
    {
        TransactionSource.Manual => "MANUAL",
        TransactionSource.QuickText => "QUICK_TEXT",
        TransactionSource.Notification => "NOTIFICATION",
        TransactionSource.Voice => "VOICE",
        TransactionSource.Ocr => "OCR",
        _ => throw new ArgumentOutOfRangeException(nameof(value), value, null)
    };

    private static TransactionSource ParseTransactionSource(string value) => value switch
    {
        "MANUAL" => TransactionSource.Manual,
        "QUICK_TEXT" => TransactionSource.QuickText,
        "NOTIFICATION" => TransactionSource.Notification,
        "VOICE" => TransactionSource.Voice,
        "OCR" => TransactionSource.Ocr,
        _ => throw new ArgumentOutOfRangeException(nameof(value), value, null)
    };
}
