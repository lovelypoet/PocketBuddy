using PocketBuddy.Domain.Enums;

namespace PocketBuddy.Domain.Entities;

public class Category
{
    public Guid Id { get; set; }

    /// <summary>
    /// Null for shared system/default categories; set to the owning user's ID for custom categories.
    /// </summary>
    public string? UserId { get; set; }

    public string Name { get; set; } = string.Empty;
    public CategoryType Type { get; set; }
    public string IconKey { get; set; } = "category";
    public long ColorHex { get; set; } = 0xFF263D35;
    public bool IsDefault { get; set; }
    public int SortOrder { get; set; }
    public DateTimeOffset UpdatedAt { get; set; }
    public bool IsDeleted { get; set; }

    public ICollection<Transaction> Transactions { get; set; } = [];
    public ICollection<Budget> Budgets { get; set; } = [];
    public ICollection<KeywordRule> KeywordRules { get; set; } = [];
}
