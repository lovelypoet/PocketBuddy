using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Metadata.Builders;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Repository.Identity;

namespace PocketBuddy.Repository.Data.Configurations;

public sealed class KeywordRuleConfiguration : IEntityTypeConfiguration<KeywordRule>
{
    public void Configure(EntityTypeBuilder<KeywordRule> builder)
    {
        builder.ToTable("keyword_rules");

        builder.HasKey(k => k.Id);

        builder.Property(k => k.UserId)
            .HasMaxLength(450)
            .IsRequired();

        builder.Property(k => k.Keyword)
            .HasMaxLength(100)
            .IsRequired();

        builder.Property(k => k.CategoryId)
            .IsRequired();

        builder.Property(k => k.Type)
            .HasConversion(EnumValueConverters.TransactionTypeConverter)
            .HasMaxLength(20)
            .IsRequired();

        builder.Property(k => k.UsageCount)
            .HasDefaultValue(1)
            .IsRequired();

        builder.Property(k => k.UpdatedAt)
            .IsRequired();

        builder.Property(k => k.IsDeleted)
            .HasDefaultValue(false)
            .IsRequired();

        builder.HasOne<ApplicationUser>()
            .WithMany()
            .HasForeignKey(k => k.UserId)
            .OnDelete(DeleteBehavior.Restrict);

        builder.HasOne(k => k.Category)
            .WithMany(c => c.KeywordRules)
            .HasForeignKey(k => k.CategoryId)
            .OnDelete(DeleteBehavior.Restrict);

        builder.HasIndex(k => new { k.UserId, k.Keyword, k.Type })
            .HasFilter("\"IsDeleted\" = false")
            .IsUnique();

        builder.HasIndex(k => new { k.UserId, k.UpdatedAt });
    }
}
