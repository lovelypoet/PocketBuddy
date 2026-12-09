using System.Globalization;
using System.Net;
using System.Text;
using System.Text.Json;
using System.Text.Json.Serialization;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Options;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Ocr;

public interface IReceiptOcrService
{
    Task<ServiceResult<ReceiptOcrResponse>> AnalyzeReceiptAsync(
        ReceiptOcrRequest request,
        CancellationToken cancellationToken = default);
}

public sealed class GeminiReceiptOcrService(
    IHttpClientFactory httpClientFactory,
    IOptions<GeminiReceiptOcrOptions> optionsAccessor,
    IConfiguration configuration,
    ILogger<GeminiReceiptOcrService> logger) : IReceiptOcrService
{
    private const int MaxDecodedBytes = 6 * 1024 * 1024;
    private static readonly HashSet<string> AllowedMimeTypes = new(StringComparer.OrdinalIgnoreCase)
    {
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp"
    };

    private static readonly string[] DefaultFallbackModels =
    [
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-flash-latest"
    ];

    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        PropertyNameCaseInsensitive = true,
        NumberHandling = JsonNumberHandling.AllowReadingFromString
    };

    public async Task<ServiceResult<ReceiptOcrResponse>> AnalyzeReceiptAsync(
        ReceiptOcrRequest request,
        CancellationToken cancellationToken = default)
    {
        var opts = optionsAccessor.Value;
        var apiKey = !string.IsNullOrWhiteSpace(opts.ApiKey)
            ? opts.ApiKey.Trim()
            : (configuration["GEMINI_API_KEY"] ?? string.Empty).Trim();

        if (string.IsNullOrWhiteSpace(apiKey))
        {
            return ServiceResult<ReceiptOcrResponse>.Fail(
                StatusCodes.Status503ServiceUnavailable,
                "GEMINI_NOT_CONFIGURED: Gemini API key is not configured on the server.");
        }

        var cleanBase64 = StripDataUriPrefix(request.ImageBase64, out var detectedMime);
        if (string.IsNullOrWhiteSpace(cleanBase64))
        {
            return ServiceResult<ReceiptOcrResponse>.Fail(
                StatusCodes.Status400BadRequest,
                "Receipt image data is required.");
        }

        byte[] decoded;
        try
        {
            decoded = Convert.FromBase64String(cleanBase64);
        }
        catch (FormatException)
        {
            return ServiceResult<ReceiptOcrResponse>.Fail(
                StatusCodes.Status400BadRequest,
                "Invalid base64 image payload.");
        }

        if (decoded.Length == 0 || decoded.Length > MaxDecodedBytes)
        {
            return ServiceResult<ReceiptOcrResponse>.Fail(
                StatusCodes.Status400BadRequest,
                "Receipt image must be between 1 byte and 6 MB.");
        }

        var mime = !string.IsNullOrWhiteSpace(detectedMime) ? detectedMime : request.MimeType;
        if (string.Equals(mime, "image/jpg", StringComparison.OrdinalIgnoreCase))
        {
            mime = "image/jpeg";
        }
        if (!AllowedMimeTypes.Contains(mime))
        {
            return ServiceResult<ReceiptOcrResponse>.Fail(
                StatusCodes.Status400BadRequest,
                "Unsupported image format. Please use JPEG, PNG, or WebP.");
        }

        var targetLang = string.Equals(request.TargetLanguage?.Trim(), "en", StringComparison.OrdinalIgnoreCase)
            ? "English"
            : "Vietnamese";
        var defaultCurrency = NormalizeCurrencyCode(request.DefaultCurrency, "VND");
        var prompt = BuildReceiptPrompt(targetLang, defaultCurrency, request.CategoryNames);

        var modelsToTry = BuildModelFallbackChain(opts.Model);
        var baseUrl = (string.IsNullOrWhiteSpace(opts.BaseUrl)
            ? "https://generativelanguage.googleapis.com/v1beta"
            : opts.BaseUrl).TrimEnd('/');

        var client = httpClientFactory.CreateClient(nameof(GeminiReceiptOcrService));
        client.Timeout = TimeSpan.FromSeconds(40);

        var payloadObj = new
        {
            contents = new[]
            {
                new
                {
                    parts = new object[]
                    {
                        new { text = prompt },
                        new
                        {
                            inline_data = new
                            {
                                mime_type = mime,
                                data = cleanBase64
                            }
                        }
                    }
                }
            },
            generationConfig = new
            {
                temperature = 0.1,
                responseMimeType = "application/json"
            }
        };
        var serializedPayload = JsonSerializer.Serialize(payloadObj);

        int lastStatus = StatusCodes.Status502BadGateway;
        string lastError = "Failed to analyze receipt with Gemini.";

        foreach (var model in modelsToTry)
        {
            var url = $"{baseUrl}/models/{Uri.EscapeDataString(model)}:generateContent?key={Uri.EscapeDataString(apiKey)}";
            using var httpReq = new HttpRequestMessage(HttpMethod.Post, url)
            {
                Content = new StringContent(serializedPayload, Encoding.UTF8, "application/json")
            };

            HttpResponseMessage httpResp;
            try
            {
                httpResp = await client.SendAsync(httpReq, cancellationToken);
            }
            catch (Exception ex) when (ex is HttpRequestException or TaskCanceledException)
            {
                logger.LogWarning(ex, "Gemini OCR HTTP call failed for model {Model}", model);
                lastStatus = StatusCodes.Status504GatewayTimeout;
                lastError = "Gemini OCR timed out or could not be reached.";
                continue;
            }

            using (httpResp)
            {
                var body = await httpResp.Content.ReadAsStringAsync(cancellationToken);
                if (!httpResp.IsSuccessStatusCode)
                {
                    var statusInt = (int)httpResp.StatusCode;
                    logger.LogWarning("Gemini OCR returned HTTP {Status} for model {Model}", statusInt, model);
                    lastStatus = statusInt == (int)HttpStatusCode.TooManyRequests
                        ? StatusCodes.Status429TooManyRequests
                        : StatusCodes.Status502BadGateway;
                    lastError = statusInt == (int)HttpStatusCode.TooManyRequests
                        ? "Gemini free-tier rate limit reached. Please wait a minute or use offline OCR."
                        : $"Gemini OCR error (HTTP {statusInt}).";

                    // Retry next fallback model on 404 (model unavailable) or 429 (model-specific quota) or 503
                    if (statusInt is 404 or 429 or 503)
                    {
                        continue;
                    }
                    return ServiceResult<ReceiptOcrResponse>.Fail(lastStatus, lastError);
                }

                var parsed = ParseGeminiEnvelope(body, defaultCurrency, model);
                if (parsed is not null)
                {
                    return ServiceResult<ReceiptOcrResponse>.Ok(parsed);
                }

                lastStatus = StatusCodes.Status502BadGateway;
                lastError = "Gemini returned an unreadable receipt response.";
            }
        }

        return ServiceResult<ReceiptOcrResponse>.Fail(lastStatus, lastError);
    }

    public static ReceiptOcrResponse? ParseGeminiEnvelope(
        string responseJson,
        string defaultCurrency,
        string modelUsed)
    {
        try
        {
            using var doc = JsonDocument.Parse(responseJson);
            if (!doc.RootElement.TryGetProperty("candidates", out var candidates) ||
                candidates.ValueKind != JsonValueKind.Array ||
                candidates.GetArrayLength() == 0)
            {
                return null;
            }

            var firstCandidate = candidates[0];
            if (!firstCandidate.TryGetProperty("content", out var content) ||
                !content.TryGetProperty("parts", out var parts) ||
                parts.ValueKind != JsonValueKind.Array ||
                parts.GetArrayLength() == 0)
            {
                return null;
            }

            var rawText = parts[0].TryGetProperty("text", out var textElem) ? textElem.GetString() : null;
            if (string.IsNullOrWhiteSpace(rawText))
            {
                return null;
            }

            var jsonText = UnwrapCodeFence(rawText);
            var extraction = JsonSerializer.Deserialize<GeminiReceiptPayload>(jsonText, JsonOptions);
            if (extraction is null)
            {
                return null;
            }

            var currency = NormalizeCurrencyCode(extraction.CurrencyCode, defaultCurrency);
            var minorFactor = GetMinorFactor(currency);

            var items = new List<ReceiptOcrItemDto>();
            if (extraction.Items is not null)
            {
                foreach (var it in extraction.Items)
                {
                    var orig = it.OriginalName?.Trim();
                    var trans = it.TranslatedName?.Trim();
                    if (string.IsNullOrWhiteSpace(orig) && string.IsNullOrWhiteSpace(trans))
                    {
                        continue;
                    }
                    var qty = it.Quantity is > 0.0 and < 10_000.0 ? it.Quantity.Value : 1.0;
                    var lineMajor = it.LineTotal ?? (it.UnitPrice.HasValue ? it.UnitPrice.Value * qty : null);
                    var unitMajor = it.UnitPrice ?? (lineMajor.HasValue && qty > 0 ? lineMajor.Value / qty : null);
                    var lineMinor = ToMinor(lineMajor, minorFactor);
                    var unitMinor = ToMinor(unitMajor, minorFactor);
                    if (lineMinor <= 0 && unitMinor <= 0) continue;

                    items.Add(new ReceiptOcrItemDto(
                        OriginalName: string.IsNullOrWhiteSpace(orig) ? trans! : orig,
                        TranslatedName: string.IsNullOrWhiteSpace(trans) ? orig! : trans,
                        Quantity: Math.Round(qty, 2),
                        UnitPriceMinor: unitMinor > 0 ? unitMinor : lineMinor,
                        LineTotalMinor: lineMinor > 0 ? lineMinor : unitMinor));
                }
            }

            var totalMinor = extraction.TotalAmount.HasValue && extraction.TotalAmount.Value > 0
                ? ToMinor(extraction.TotalAmount.Value, minorFactor)
                : (items.Count > 0 ? items.Sum(i => i.LineTotalMinor) : (long?)null);

            var cleanDate = ValidateIsoDate(extraction.TransactionDate);
            var cleanLang = extraction.DetectedLanguage?.Trim().ToLowerInvariant();
            if (cleanLang is { Length: > 10 }) cleanLang = cleanLang[..10];

            return new ReceiptOcrResponse(
                MerchantName: extraction.MerchantName?.Trim().NullIfEmpty(),
                CurrencyCode: currency,
                TotalAmountMinor: totalMinor > 0 ? totalMinor : null,
                TransactionDate: cleanDate,
                DetectedLanguage: cleanLang.NullIfEmpty(),
                SuggestedCategoryName: extraction.SuggestedCategoryName?.Trim().NullIfEmpty(),
                Items: items,
                ModelUsed: modelUsed);
        }
        catch
        {
            return null;
        }
    }

    private static string BuildReceiptPrompt(
        string targetLanguage,
        string defaultCurrency,
        IReadOnlyList<string>? categoryNames)
    {
        var categoryHint = categoryNames is { Count: > 0 }
            ? $"Choose suggestedCategoryName strictly from this list if one fits: [{string.Join(", ", categoryNames.Take(25))}]."
            : "Provide a concise expense category name in " + targetLanguage + " (e.g., Ăn uống / Food & Dining, Mua sắm / Shopping, Cà phê & Đồ uống / Coffee & Drinks, Di chuyển / Transport, Sức khỏe / Health).";

        return $$"""
            You are an expert multilingual receipt OCR & translation engine for a personal finance app.
            Analyze the receipt image (which may be in Italian, French, Vietnamese, English, German, Spanish, Japanese, Korean, etc.) and return ONLY a single valid JSON object matching this exact schema:
            {
              "merchantName": string or null,
              "currencyCode": "VND" | "EUR" | "USD" | "GBP" | "JPY",
              "totalAmount": number or null,
              "transactionDate": "YYYY-MM-DD" or null,
              "detectedLanguage": two-letter ISO 639-1 code (e.g. "it", "fr", "vi", "en", "de", "es", "ja") or null,
              "suggestedCategoryName": string or null,
              "items": [
                {
                  "originalName": string,
                  "translatedName": string,
                  "quantity": number,
                  "unitPrice": number,
                  "lineTotal": number
                }
              ]
            }

            Strict rules:
            1. totalAmount MUST be the FINAL amount actually paid (e.g. TOTAL TTC, TOTALE COMPLESSIVO, IMPORTO PAGATO, TỔNG THANH TOÁN, GRAND TOTAL).
               NEVER return Cash Tendered (Khách đưa, Contanti, Espèces, Gegeben), Change (Tiền thừa, Resto, Rendu, Rückgeld), or Subtotal before discount as totalAmount.
            2. Return all amounts in MAJOR currency units as plain numbers (e.g. 14.35 for 14,35 EUR; 185000 for 185.000 VND).
            3. If currency is ambiguous, default to "{{defaultCurrency}}".
            4. For each purchased item, expand supermarket abbreviations (e.g. "ACQUA NAT." -> "Nước suối không ga", "PRSC.CRUDO" -> "Thịt nguội Prosciutto") and write a natural {{targetLanguage}} name in translatedName while keeping the receipt text in originalName.
            5. Exclude tax/VAT/TVA/IVA rows, cash tendered, change, loyalty points, and discounts from items.
            6. {{categoryHint}}
            """;
    }

    private static IReadOnlyList<string> BuildModelFallbackChain(string? configuredModel)
    {
        var list = new List<string>();
        if (!string.IsNullOrWhiteSpace(configuredModel))
        {
            list.Add(configuredModel.Trim());
        }
        foreach (var fallback in DefaultFallbackModels)
        {
            if (!list.Contains(fallback, StringComparer.OrdinalIgnoreCase))
            {
                list.Add(fallback);
            }
        }
        return list;
    }

    private static string StripDataUriPrefix(string raw, out string? detectedMime)
    {
        detectedMime = null;
        var trimmed = raw.Trim();
        if (trimmed.StartsWith("data:", StringComparison.OrdinalIgnoreCase))
        {
            var commaIdx = trimmed.IndexOf(',');
            if (commaIdx > 5)
            {
                var header = trimmed[5..commaIdx];
                var semiIdx = header.IndexOf(';');
                detectedMime = semiIdx > 0 ? header[..semiIdx].Trim() : header.Trim();
                return trimmed[(commaIdx + 1)..].Trim();
            }
        }
        return trimmed;
    }

    private static string UnwrapCodeFence(string raw)
    {
        var trimmed = raw.Trim();
        if (!trimmed.StartsWith("```", StringComparison.Ordinal))
        {
            return trimmed;
        }
        var firstNewline = trimmed.IndexOf('\n');
        var lastFence = trimmed.LastIndexOf("```", StringComparison.Ordinal);
        if (firstNewline > 0 && lastFence > firstNewline)
        {
            return trimmed[(firstNewline + 1)..lastFence].Trim();
        }
        return trimmed;
    }

    private static string NormalizeCurrencyCode(string? code, string fallback)
    {
        return (code?.Trim().ToUpperInvariant()) switch
        {
            "VND" or "VNĐ" => "VND",
            "EUR" or "EURO" or "EU" or "€" => "EUR",
            "USD" or "$" => "USD",
            "GBP" or "£" => "GBP",
            "JPY" or "¥" => "JPY",
            _ => fallback
        };
    }

    private static double GetMinorFactor(string currencyCode) =>
        currencyCode is "VND" or "JPY" ? 1.0 : 100.0;

    private static long ToMinor(double? major, double factor)
    {
        if (!major.HasValue || double.IsNaN(major.Value) || double.IsInfinity(major.Value) || major.Value <= 0)
        {
            return 0L;
        }
        return (long)Math.Round(major.Value * factor, MidpointRounding.AwayFromZero);
    }

    private static string? ValidateIsoDate(string? raw)
    {
        if (string.IsNullOrWhiteSpace(raw)) return null;
        return DateOnly.TryParseExact(raw.Trim(), "yyyy-MM-dd", CultureInfo.InvariantCulture, DateTimeStyles.None, out var d)
            ? d.ToString("yyyy-MM-dd", CultureInfo.InvariantCulture)
            : null;
    }

    private sealed class GeminiReceiptPayload
    {
        public string? MerchantName { get; set; }
        public string? CurrencyCode { get; set; }
        public double? TotalAmount { get; set; }
        public string? TransactionDate { get; set; }
        public string? DetectedLanguage { get; set; }
        public string? SuggestedCategoryName { get; set; }
        public List<GeminiReceiptItemPayload>? Items { get; set; }
    }

    private sealed class GeminiReceiptItemPayload
    {
        public string? OriginalName { get; set; }
        public string? TranslatedName { get; set; }
        public double? Quantity { get; set; }
        public double? UnitPrice { get; set; }
        public double? LineTotal { get; set; }
    }
}

internal static class OcrStringExtensions
{
    public static string? NullIfEmpty(this string? value) =>
        string.IsNullOrWhiteSpace(value) ? null : value;
}

internal static class StatusCodes
{
    public const int Status400BadRequest = 400;
    public const int Status429TooManyRequests = 429;
    public const int Status502BadGateway = 502;
    public const int Status503ServiceUnavailable = 503;
    public const int Status504GatewayTimeout = 504;
}
