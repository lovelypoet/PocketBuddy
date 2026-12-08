using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Metadata.Builders;
using PocketBuddy.Domain.Entities;

namespace PocketBuddy.Repository.Data.Configurations;

public sealed class TransactionItemConfiguration : IEntityTypeConfiguration<TransactionItem>
{
    public void Configure(EntityTypeBuilder<TransactionItem> builder)
    {
        builder.ToTable("transaction_items");

        builder.HasKey(ti => ti.Id);

        builder.Property(ti => ti.TransactionId)
            .IsRequired();

        builder.Property(ti => ti.ItemName)
            .HasMaxLength(200)
            .IsRequired();

        builder.Property(ti => ti.Quantity)
            .HasDefaultValue(1.0)
            .IsRequired();

        builder.Property(ti => ti.UnitPrice)
            .IsRequired();

        builder.Property(ti => ti.LineTotal)
            .IsRequired();

        builder.Property(ti => ti.UpdatedAt)
            .IsRequired();

        builder.Property(ti => ti.IsDeleted)
            .HasDefaultValue(false)
            .IsRequired();

        builder.HasIndex(ti => ti.TransactionId);
    }
}
