using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using PocketBuddy.Services.Common;

namespace PocketBuddy.Api.Controllers;

[ApiController]
[Authorize]
public abstract class AuthenticatedControllerBase : ControllerBase
{
    protected string? GetUserId() =>
        User.FindFirstValue(ClaimTypes.NameIdentifier)
        ?? User.FindFirstValue(JwtRegisteredClaimNames.Sub);

    protected IActionResult ToActionResult<T>(ServiceResult<T> result)
    {
        if (result.Succeeded)
        {
            return StatusCode(result.StatusCode, result.Data);
        }

        return Problem(
            statusCode: result.StatusCode,
            title: result.Error);
    }

    protected IActionResult ToActionResult(ServiceResult result)
    {
        if (result.Succeeded)
        {
            return StatusCode(result.StatusCode);
        }

        return Problem(
            statusCode: result.StatusCode,
            title: result.Error);
    }
}
