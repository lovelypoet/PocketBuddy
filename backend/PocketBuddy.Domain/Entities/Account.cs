using PocketBuddy.Domain.Enums;

namespace PocketBuddy.Domain.Entities;

public class Account
{
    public Guid Id { get; set; }
    public string UserId { get; set; } = string.Empty;
    public string Name { get; set; } = string.Empty;
    public AccountType Type { get; set; }
    public long InitialBalance { get; set; }
    public string CurrencyCode { get; set; } = "VND";
    public string IconKey { get; set; } = "wallet";
    public long ColorHex { get; set; } = 0xFF263D35;
    public string? LinkedPackageName { get; set; }
    public bool IsArchived { get; set; }
    public long CreatedAt { get; set; }
    public DateTimeOffset UpdatedAt { get; set; }
    public bool IsDeleted { get; set; }

    public ICollection<Transaction> Transactions { get; set; } = [];
    public ICollection<Transaction> IncomingTransfers { get; set; } = [];
}
