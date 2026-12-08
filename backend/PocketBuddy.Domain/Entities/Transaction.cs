using PocketBuddy.Domain.Enums;

namespace PocketBuddy.Domain.Entities;

public class Transaction
{
    public Guid Id { get; set; }
    public string UserId { get; set; } = string.Empty;
    public TransactionType Type { get; set; }
    public long Amount { get; set; }
    public string CurrencyCode { get; set; } = "VND";
    public Guid AccountId { get; set; }
    public Guid? ToAccountId { get; set; }
    public long? ToAmount { get; set; }
    public Guid? CategoryId { get; set; }
    public string? MerchantName { get; set; }
    public string? Note { get; set; }
    public long TransactionTimeMillis { get; set; }
    public TransactionSource Source { get; set; } = TransactionSource.Manual;
    public long CreatedAt { get; set; }
    public DateTimeOffset UpdatedAt { get; set; }
    public bool IsDeleted { get; set; }

    public Account Account { get; set; } = null!;
    public Account? ToAccount { get; set; }
    public Category? Category { get; set; }
    public ICollection<TransactionItem> Items { get; set; } = [];
}
