using System.Net;
using Microsoft.AspNetCore.Mvc.Testing;

namespace PocketBuddy.Api.Tests;

public sealed class PublicPagesTests : IClassFixture<WebApplicationFactory<Program>>
{
    private readonly HttpClient _client;

    public PublicPagesTests(WebApplicationFactory<Program> factory)
    {
        _client = factory.CreateClient();
    }

    [Theory]
    [InlineData("/", "PocketBuddy — Personal Finance App")]
    [InlineData("/privacy", "Privacy Policy — PocketBuddy")]
    [InlineData("/terms", "Terms of Service — PocketBuddy")]
    [InlineData("/data-deletion", "Data Deletion — PocketBuddy")]
    public async Task PublicPagesReturnHtmlOk(string path, string expectedTitle)
    {
        var response = await _client.GetAsync(path);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        Assert.Equal("text/html", response.Content.Headers.ContentType?.MediaType);
        var html = await response.Content.ReadAsStringAsync();
        Assert.Contains(expectedTitle, html);
        Assert.Contains("/privacy", html);
        Assert.Contains("/terms", html);
        Assert.Contains("/data-deletion", html);
    }

    [Theory]
    [InlineData("/")]
    [InlineData("/privacy")]
    [InlineData("/terms")]
    [InlineData("/data-deletion")]
    public async Task PublicPagesSupportHeadRequestsForCrawlers(string path)
    {
        using var request = new HttpRequestMessage(HttpMethod.Head, path);
        var response = await _client.SendAsync(request);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
    }
}
