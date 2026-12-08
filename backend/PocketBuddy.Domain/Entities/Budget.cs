namespace PocketBuddy.Domain.Entities;

public class Budget
{
    public Guid Id { get; set; }
    public string UserId { get; set; } = string.Empty;
    public Guid CategoryId { get; set; }
    public string YearMonth { get; set; } = string.Empty;
    public long LimitAmount { get; set; }
    public DateTimeOffset UpdatedAt { get; set; }
    public bool IsDeleted { get; set; }

    public Category Category { get; set; } = null!;
}
