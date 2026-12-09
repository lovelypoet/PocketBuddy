using Microsoft.AspNetCore.Mvc;
using PocketBuddy.Services.Sync;

namespace PocketBuddy.Api.Controllers;

[Route("api/sync")]
public sealed class SyncController(ISyncService syncService) : AuthenticatedControllerBase
{
    [HttpPost]
    [ProducesResponseType(typeof(SyncResponse), StatusCodes.Status200OK)]
    [ProducesResponseType(typeof(ProblemDetails), StatusCodes.Status400BadRequest)]
    [ProducesResponseType(StatusCodes.Status401Unauthorized)]
    public async Task<IActionResult> Sync(
        [FromBody] SyncRequest request,
        CancellationToken cancellationToken = default)
    {
        var userId = GetUserId();
        if (userId is null)
        {
            return Unauthorized();
        }

        var result = await syncService.SyncAsync(userId, request, cancellationToken);
        return ToActionResult(result);
    }

    [HttpGet("pull")]
    [ProducesResponseType(typeof(SyncResponse), StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status401Unauthorized)]
    public async Task<IActionResult> Pull(
        [FromQuery] DateTimeOffset? since = null,
        CancellationToken cancellationToken = default)
    {
        var userId = GetUserId();
        if (userId is null)
        {
            return Unauthorized();
        }

        var result = await syncService.PullAsync(userId, since, cancellationToken);
        return ToActionResult(result);
    }
}
