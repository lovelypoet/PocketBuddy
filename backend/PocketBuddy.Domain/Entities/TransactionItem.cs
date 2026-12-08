namespace PocketBuddy.Domain.Entities;

public class TransactionItem
{
    public Guid Id { get; set; }
    public Guid TransactionId { get; set; }
    public string ItemName { get; set; } = string.Empty;
    public double Quantity { get; set; } = 1.0;
    public long UnitPrice { get; set; }
    public long LineTotal { get; set; }
    public DateTimeOffset UpdatedAt { get; set; }
    public bool IsDeleted { get; set; }

    public Transaction Transaction { get; set; } = null!;
}
