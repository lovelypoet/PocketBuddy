using PocketBuddy.Services.Common;

namespace PocketBuddy.Services.Sync;

public interface ISyncService
{
    Task<ServiceResult<SyncResponse>> SyncAsync(
        string userId,
        SyncRequest request,
        CancellationToken cancellationToken = default);

    Task<ServiceResult<SyncResponse>> PullAsync(
        string userId,
        DateTimeOffset? since,
        CancellationToken cancellationToken = default);
}
