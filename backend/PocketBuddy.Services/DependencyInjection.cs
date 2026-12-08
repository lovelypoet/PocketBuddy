using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using PocketBuddy.Services.Auth;

namespace PocketBuddy.Services;

public static class DependencyInjection
{
    public static IServiceCollection AddApplicationServices(
        this IServiceCollection services,
        IConfiguration configuration)
    {
        services.Configure<JwtOptions>(configuration.GetSection(JwtOptions.SectionName));
        services.Configure<ExternalAuthOptions>(configuration.GetSection(ExternalAuthOptions.SectionName));

        services.AddHttpClient(nameof(GoogleAuthVerifier));
        services.AddHttpClient(nameof(FacebookAuthVerifier));

        services.AddScoped<IJwtTokenService, JwtTokenService>();
        services.AddScoped<IExternalAuthVerifier, GoogleAuthVerifier>();
        services.AddScoped<IExternalAuthVerifier, FacebookAuthVerifier>();
        services.AddScoped<IAuthService, AuthService>();

        return services;
    }
}
