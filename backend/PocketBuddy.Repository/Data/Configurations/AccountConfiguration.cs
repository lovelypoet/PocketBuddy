using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Metadata.Builders;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Repository.Identity;

namespace PocketBuddy.Repository.Data.Configurations;

public sealed class AccountConfiguration : IEntityTypeConfiguration<Account>
{
    public void Configure(EntityTypeBuilder<Account> builder)
    {
        builder.ToTable("accounts");

        builder.HasKey(a => a.Id);

        builder.Property(a => a.UserId)
            .HasMaxLength(450)
            .IsRequired();

        builder.Property(a => a.Name)
            .HasMaxLength(100)
            .IsRequired();

        builder.Property(a => a.Type)
            .HasConversion(EnumValueConverters.AccountTypeConverter)
            .HasMaxLength(20)
            .IsRequired();

        builder.Property(a => a.InitialBalance)
            .HasDefaultValue(0L)
            .IsRequired();

        builder.Property(a => a.CurrencyCode)
            .HasMaxLength(10)
            .HasDefaultValue("VND")
            .IsRequired();

        builder.Property(a => a.IconKey)
            .HasMaxLength(50)
            .HasDefaultValue("wallet")
            .IsRequired();

        builder.Property(a => a.ColorHex)
            .HasDefaultValue(0xFF263D35L)
            .IsRequired();

        builder.Property(a => a.LinkedPackageName)
            .HasMaxLength(200);

        builder.Property(a => a.IsArchived)
            .HasDefaultValue(false)
            .IsRequired();

        builder.Property(a => a.CreatedAt)
            .IsRequired();

        builder.Property(a => a.UpdatedAt)
            .IsRequired();

        builder.Property(a => a.IsDeleted)
            .HasDefaultValue(false)
            .IsRequired();

        builder.HasOne<ApplicationUser>()
            .WithMany()
            .HasForeignKey(a => a.UserId)
            .OnDelete(DeleteBehavior.Restrict);

        builder.HasIndex(a => a.UserId);
        builder.HasIndex(a => new { a.UserId, a.UpdatedAt });
    }
}
