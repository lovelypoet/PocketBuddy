namespace PocketBuddy.Services.Common;

public static class UtcClock
{
    public static DateTimeOffset NowMillis() =>
        DateTimeOffset.FromUnixTimeMilliseconds(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
}

public sealed record ServiceResult<T>(
    bool Succeeded,
    int StatusCode,
    string? Error,
    T? Data)
{
    public static ServiceResult<T> Ok(T data, int statusCode = 200) => new(true, statusCode, null, data);
    public static ServiceResult<T> Fail(int statusCode, string error) => new(false, statusCode, error, default);
}

public sealed record ServiceResult(
    bool Succeeded,
    int StatusCode,
    string? Error)
{
    public static ServiceResult NoContent() => new(true, 204, null);
    public static ServiceResult Fail(int statusCode, string error) => new(false, statusCode, error);
}
