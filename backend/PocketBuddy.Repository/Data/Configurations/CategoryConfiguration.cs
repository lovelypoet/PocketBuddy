using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Metadata.Builders;
using PocketBuddy.Domain.Entities;
using PocketBuddy.Repository.Identity;

namespace PocketBuddy.Repository.Data.Configurations;

public sealed class CategoryConfiguration : IEntityTypeConfiguration<Category>
{
    public void Configure(EntityTypeBuilder<Category> builder)
    {
        builder.ToTable("categories");

        builder.HasKey(c => c.Id);

        builder.Property(c => c.UserId)
            .HasMaxLength(450);

        builder.Property(c => c.Name)
            .HasMaxLength(100)
            .IsRequired();

        builder.Property(c => c.Type)
            .HasConversion(EnumValueConverters.CategoryTypeConverter)
            .HasMaxLength(20)
            .IsRequired();

        builder.Property(c => c.IconKey)
            .HasMaxLength(50)
            .HasDefaultValue("category")
            .IsRequired();

        builder.Property(c => c.ColorHex)
            .HasDefaultValue(0xFF263D35L)
            .IsRequired();

        builder.Property(c => c.IsDefault)
            .HasDefaultValue(false)
            .IsRequired();

        builder.Property(c => c.SortOrder)
            .HasDefaultValue(0)
            .IsRequired();

        builder.Property(c => c.UpdatedAt)
            .IsRequired();

        builder.Property(c => c.IsDeleted)
            .HasDefaultValue(false)
            .IsRequired();

        builder.HasOne<ApplicationUser>()
            .WithMany()
            .HasForeignKey(c => c.UserId)
            .OnDelete(DeleteBehavior.Restrict);

        builder.HasIndex(c => c.UserId);
        builder.HasIndex(c => new { c.UserId, c.UpdatedAt });
    }
}
