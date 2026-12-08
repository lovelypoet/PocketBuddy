using PocketBuddy.Domain.Enums;

namespace PocketBuddy.Domain.Entities;

public class KeywordRule
{
    public Guid Id { get; set; }
    public string UserId { get; set; } = string.Empty;
    public string Keyword { get; set; } = string.Empty;
    public Guid CategoryId { get; set; }
    public TransactionType Type { get; set; }
    public int UsageCount { get; set; } = 1;
    public DateTimeOffset UpdatedAt { get; set; }
    public bool IsDeleted { get; set; }

    public Category Category { get; set; } = null!;
}
