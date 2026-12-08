namespace PocketBuddy.Services.Auth;

public interface IExternalAuthVerifier
{
    string Provider { get; }
    Task<ExternalUserInfo?> VerifyAsync(string token, CancellationToken cancellationToken = default);
}
