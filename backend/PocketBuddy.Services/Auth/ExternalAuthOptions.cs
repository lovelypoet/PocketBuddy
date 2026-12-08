namespace PocketBuddy.Services.Auth;

public sealed class ExternalAuthOptions
{
    public const string SectionName = "ExternalAuth";

    public GoogleAuthOptions Google { get; set; } = new();
    public FacebookAuthOptions Facebook { get; set; } = new();
}

public sealed class GoogleAuthOptions
{
    /// <summary>
    /// Allowed Google OAuth Client IDs (e.g., Android client ID and Web client ID).
    /// </summary>
    public string[] ClientIds { get; set; } = [];
}

public sealed class FacebookAuthOptions
{
    public string AppId { get; set; } = string.Empty;
    public string AppSecret { get; set; } = string.Empty;
}
