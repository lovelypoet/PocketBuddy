using System.Net;
using System.Text;
using System.Text.Json;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using Microsoft.Extensions.Options;
using PocketBuddy.Services.Ocr;

namespace PocketBuddy.Api.Tests;

public sealed class ReceiptOcrTests
{
    private static readonly string TinyPngBase64 = Convert.ToBase64String([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);

    [Fact]
    public void ParseGeminiEnvelopeExtractsItalianReceiptAndVietnameseTranslations()
    {
        var innerJson = JsonSerializer.Serialize(new
        {
            merchantName = "Esselunga Milano",
            currencyCode = "EUR",
            totalAmount = 14.35,
            transactionDate = "2026-12-08",
            detectedLanguage = "it",
            suggestedCategoryName = "Ăn uống",
            items = new object[]
            {
                new { originalName = "ACQUA NATURALE 1.5L", translatedName = "Nước suối không ga 1.5L", quantity = 2, unitPrice = 0.45, lineTotal = 0.90 },
                new { originalName = "PRSC.CRUDO 100G", translatedName = "Thịt nguội Prosciutto 100g", quantity = 1, unitPrice = 3.95, lineTotal = 3.95 },
                new { originalName = "PASTA BARILLA", translatedName = "Mì Ý Barilla", quantity = 1, unitPrice = 1.50, lineTotal = 1.50 }
            }
        });

        var envelope = JsonSerializer.Serialize(new
        {
            candidates = new[]
            {
                new { content = new { parts = new[] { new { text = innerJson } } } }
            }
        });

        var parsed = GeminiReceiptOcrService.ParseGeminiEnvelope(envelope, "VND", "gemini-2.5-flash");

        Assert.NotNull(parsed);
        Assert.Equal("Esselunga Milano", parsed.MerchantName);
        Assert.Equal("EUR", parsed.CurrencyCode);
        Assert.Equal(1435L, parsed.TotalAmountMinor);
        Assert.Equal("2026-12-08", parsed.TransactionDate);
        Assert.Equal("it", parsed.DetectedLanguage);
        Assert.Equal("Ăn uống", parsed.SuggestedCategoryName);
        Assert.Equal(3, parsed.Items.Count);
        Assert.Equal("Nước suối không ga 1.5L", parsed.Items[0].TranslatedName);
        Assert.Equal(90L, parsed.Items[0].LineTotalMinor);
    }

    [Fact]
    public async Task AnalyzeReceiptReturns503WhenGeminiApiKeyMissing()
    {
        var service = CreateService(apiKey: string.Empty, handler: new StubHandler(_ => new HttpResponseMessage(HttpStatusCode.OK)));

        var result = await service.AnalyzeReceiptAsync(new ReceiptOcrRequest(TinyPngBase64, "image/png"));

        Assert.False(result.Succeeded);
        Assert.Equal(503, result.StatusCode);
        Assert.Contains("GEMINI_NOT_CONFIGURED", result.Error);
    }

    [Fact]
    public async Task AnalyzeReceiptFallsBackToNextModelOnRateLimit429()
    {
        var calls = 0;
        var innerJson = """{"merchantName":"WinMart","currencyCode":"VND","totalAmount":185000,"transactionDate":"2026-12-09","detectedLanguage":"vi","suggestedCategoryName":"Ăn uống","items":[]}""";
        var envelope = JsonSerializer.Serialize(new
        {
            candidates = new[] { new { content = new { parts = new[] { new { text = innerJson } } } } }
        });

        var handler = new StubHandler(_ =>
        {
            calls++;
            if (calls == 1)
            {
                return new HttpResponseMessage(HttpStatusCode.TooManyRequests)
                {
                    Content = new StringContent("""{"error":{"message":"Quota exceeded"}}""", Encoding.UTF8, "application/json")
                };
            }
            return new HttpResponseMessage(HttpStatusCode.OK)
            {
                Content = new StringContent(envelope, Encoding.UTF8, "application/json")
            };
        });

        var service = CreateService(apiKey: "test-key", handler: handler);
        var result = await service.AnalyzeReceiptAsync(new ReceiptOcrRequest(TinyPngBase64, "image/png"));

        Assert.True(result.Succeeded);
        Assert.Equal(2, calls);
        Assert.Equal("WinMart", result.Data?.MerchantName);
        Assert.Equal(185_000L, result.Data?.TotalAmountMinor);
        Assert.Equal("gemini-2.5-flash-lite", result.Data?.ModelUsed);
    }

    private static GeminiReceiptOcrService CreateService(string apiKey, HttpMessageHandler handler)
    {
        var factory = new SingleClientFactory(new HttpClient(handler));
        var opts = Options.Create(new GeminiReceiptOcrOptions { ApiKey = apiKey });
        var config = new ConfigurationBuilder().Build();
        return new GeminiReceiptOcrService(factory, opts, config, NullLogger<GeminiReceiptOcrService>.Instance);
    }

    private sealed class StubHandler(Func<HttpRequestMessage, HttpResponseMessage> responder) : HttpMessageHandler
    {
        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
            => Task.FromResult(responder(request));
    }

    private sealed class SingleClientFactory(HttpClient client) : IHttpClientFactory
    {
        public HttpClient CreateClient(string name) => client;
    }
}
