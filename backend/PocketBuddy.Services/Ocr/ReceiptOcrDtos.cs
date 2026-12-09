using System.ComponentModel.DataAnnotations;

namespace PocketBuddy.Services.Ocr;

public sealed class GeminiReceiptOcrOptions
{
    public const string SectionName = "Gemini";

    public string ApiKey { get; set; } = string.Empty;
    public string Model { get; set; } = string.Empty;
    public string BaseUrl { get; set; } = "https://generativelanguage.googleapis.com/v1beta";
}

public sealed record ReceiptOcrRequest(
    [Required] string ImageBase64,
    [MaxLength(64)] string MimeType = "image/jpeg",
    [MaxLength(16)] string TargetLanguage = "vi",
    [MaxLength(10)] string DefaultCurrency = "VND",
    IReadOnlyList<string>? CategoryNames = null);

public sealed record ReceiptOcrItemDto(
    string OriginalName,
    string TranslatedName,
    double Quantity,
    long UnitPriceMinor,
    long LineTotalMinor);

public sealed record ReceiptOcrResponse(
    string? MerchantName,
    string CurrencyCode,
    long? TotalAmountMinor,
    string? TransactionDate,
    string? DetectedLanguage,
    string? SuggestedCategoryName,
    IReadOnlyList<ReceiptOcrItemDto> Items,
    string ModelUsed);
