using Microsoft.AspNetCore.Identity;

namespace PocketBuddy.Repository.Identity;

public class ApplicationUser : IdentityUser
{
    public string DisplayName { get; set; } = string.Empty;

    public string BaseCurrency { get; set; } = "VND";

    public int CycleStartDay { get; set; } = 1;
}
