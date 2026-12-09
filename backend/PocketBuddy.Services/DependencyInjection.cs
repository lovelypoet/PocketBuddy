using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using PocketBuddy.Services.Auth;
using PocketBuddy.Services.Finance;
using PocketBuddy.Services.Ocr;
using PocketBuddy.Services.Sync;

namespace PocketBuddy.Services;

public static class DependencyInjection
{
    public static IServiceCollection AddApplicationServices(
        this IServiceCollection services,
        IConfiguration configuration)
    {
        services.Configure<JwtOptions>(configuration.GetSection(JwtOptions.SectionName));
        services.Configure<ExternalAuthOptions>(configuration.GetSection(ExternalAuthOptions.SectionName));
        services.Configure<GeminiReceiptOcrOptions>(configuration.GetSection(GeminiReceiptOcrOptions.SectionName));

        services.AddHttpClient(nameof(GoogleAuthVerifier));
        services.AddHttpClient(nameof(FacebookAuthVerifier));
        services.AddHttpClient(nameof(GeminiReceiptOcrService));

        services.AddScoped<IJwtTokenService, JwtTokenService>();
        services.AddScoped<IExternalAuthVerifier, GoogleAuthVerifier>();
        services.AddScoped<IExternalAuthVerifier, FacebookAuthVerifier>();
        services.AddScoped<IAuthService, AuthService>();

        services.AddScoped<IAccountService, AccountService>();
        services.AddScoped<ICategoryService, CategoryService>();
        services.AddScoped<ITransactionService, TransactionService>();
        services.AddScoped<IBudgetService, BudgetService>();
        services.AddScoped<IKeywordRuleService, KeywordRuleService>();
        services.AddScoped<IProfileService, ProfileService>();
        services.AddScoped<ISyncService, SyncService>();
        services.AddScoped<IReceiptOcrService, GeminiReceiptOcrService>();

        return services;
    }
}
