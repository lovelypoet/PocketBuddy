using Microsoft.AspNetCore.Mvc;
using PocketBuddy.Services.Ocr;

namespace PocketBuddy.Api.Controllers;

[Route("api/ocr")]
public sealed class ReceiptOcrController(IReceiptOcrService receiptOcrService) : AuthenticatedControllerBase
{
    [HttpPost("receipt")]
    [RequestSizeLimit(10 * 1024 * 1024)]
    [ProducesResponseType(typeof(ReceiptOcrResponse), StatusCodes.Status200OK)]
    [ProducesResponseType(typeof(ProblemDetails), StatusCodes.Status400BadRequest)]
    [ProducesResponseType(StatusCodes.Status401Unauthorized)]
    [ProducesResponseType(typeof(ProblemDetails), StatusCodes.Status429TooManyRequests)]
    [ProducesResponseType(typeof(ProblemDetails), StatusCodes.Status503ServiceUnavailable)]
    public async Task<IActionResult> AnalyzeReceipt(
        [FromBody] ReceiptOcrRequest request,
        CancellationToken cancellationToken = default)
    {
        var userId = GetUserId();
        if (userId is null)
        {
            return Unauthorized();
        }

        var result = await receiptOcrService.AnalyzeReceiptAsync(request, cancellationToken);
        return ToActionResult(result);
    }
}
