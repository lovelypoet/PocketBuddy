using System.Net;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace PocketBuddy.Api.Controllers;

[AllowAnonymous]
[ApiExplorerSettings(IgnoreApi = true)]
public sealed class PublicPagesController(IConfiguration configuration) : ControllerBase
{
    private const string DefaultSupportEmail = "BaoPG.23BI14061@usth.edu.vn";
    private const string ProjectRepoUrl = "https://github.com/lovelypoet/PocketBuddy";
    private const string LastUpdated = "December 9, 2026";

    [AcceptVerbs("GET", "HEAD")]
    [Route("/")]
    public ContentResult Home()
    {
        var supportEmail = GetSupportEmail();
        var body = $"""
            <header class="hero">
              <div class="badge">PocketBuddy &middot; Personal Finance</div>
              <h1>Smart, offline-first personal finance &amp; budget companion.</h1>
              <p class="lead">
                PocketBuddy helps you track daily expenses, organize multi-currency wallets, manage monthly budgets,
                and optionally back up &amp; synchronize your records securely across devices.
              </p>
              <div class="nav-links">
                <a class="btn primary" href="/privacy">Privacy Policy</a>
                <a class="btn" href="/terms">Terms of Service</a>
                <a class="btn" href="/data-deletion">Data Deletion</a>
              </div>
            </header>

            <section class="grid">
              <article class="card">
                <h2>Offline-First Wallets &amp; Transactions</h2>
                <p>Record income, expenses, transfers, and receipt line items immediately on your Android device, even without an internet connection.</p>
              </article>
              <article class="card">
                <h2>Optional Cloud Backup &amp; Sync</h2>
                <p>Sign in with Email, Google, or Facebook to synchronize your wallets, categories, budgets, and transactions across devices over HTTPS.</p>
              </article>
              <article class="card">
                <h2>Privacy by Default</h2>
                <p>PocketBuddy only requests basic sign-in identity (name, email address, and profile avatar) to create your account. We never sell user data or run third-party ads.</p>
              </article>
            </section>

            <section class="card contact">
              <h2>Application &amp; Support Information</h2>
              <ul>
                <li><strong>Application Name:</strong> PocketBuddy</li>
                <li><strong>Platform:</strong> Android (<code>com.pocketbuddy.android</code>) &amp; Cloud Sync API</li>
                <li><strong>Support Contact:</strong> <a href="mailto:{supportEmail}">{supportEmail}</a></li>
                <li><strong>Source Repository:</strong> <a href="{ProjectRepoUrl}" rel="noopener noreferrer">{ProjectRepoUrl}</a></li>
              </ul>
            </section>
            """;

        return HtmlPage("PocketBuddy — Personal Finance App", body);
    }

    [AcceptVerbs("GET", "HEAD")]
    [Route("/privacy")]
    public ContentResult PrivacyPolicy()
    {
        var supportEmail = GetSupportEmail();
        var body = $"""
            <div class="breadcrumb"><a href="/">&larr; PocketBuddy Home</a></div>
            <h1>Privacy Policy</h1>
            <p class="meta">Effective &amp; Last Updated: {LastUpdated}</p>

            <section class="card">
              <h2>1. Overview</h2>
              <p>
                PocketBuddy (&ldquo;we&rdquo;, &ldquo;our&rdquo;, or &ldquo;the App&rdquo;) is a personal finance and budgeting application.
                This Privacy Policy explains what information we collect when you use the PocketBuddy mobile application and Cloud Sync API,
                how we use it, and how you can control or delete your data.
              </p>

              <h2>2. Information We Collect</h2>
              <ul>
                <li><strong>Account &amp; Sign-In Information:</strong> When you create an account using Email/Password, Google Sign-In, or Facebook Login, we collect only basic identity information: your email address, display name, profile picture URL (if provided by Google or Facebook), and provider account identifier.</li>
                <li><strong>Financial Records You Enter:</strong> Wallets/accounts, categories, transactions, receipt items, budgets, keyword rules, and app preferences (such as preferred currency and language) that you choose to synchronize to your PocketBuddy account.</li>
                <li><strong>Security &amp; Session Metadata:</strong> Hashed refresh tokens, device platform identifiers, and synchronization timestamps strictly required to keep your session secure and sync changes accurately.</li>
              </ul>
              <p>
                <strong>No sensitive Google or Facebook permissions:</strong> PocketBuddy only requests standard basic authentication scopes
                (<code>openid</code>, <code>email</code>, <code>profile</code> / <code>public_profile</code>). We do not access your contacts,
                friends list, posts, messages, or bank account credentials.
              </p>

              <h2>3. How We Use Your Information</h2>
              <ul>
                <li>Authenticate your account via Email/Password, Google Sign-In, or Facebook Login.</li>
                <li>Synchronize and restore your personal finance records across your devices.</li>
                <li>Protect your account against unauthorized access and maintain service reliability.</li>
              </ul>
              <p>
                We <strong>do not sell</strong>, rent, or trade your personal or financial data to third parties, data brokers, or advertisers.
              </p>

              <h2>4. Data Storage &amp; Security</h2>
              <p>
                Local data is stored on your device in an encrypted-at-rest Android app sandbox (SQLite/Room).
                When you sign in, synchronized data is transmitted over HTTPS/TLS and stored in a managed PostgreSQL database hosted on Neon
                and served via Render. Passwords and refresh tokens are cryptographically hashed before storage.
              </p>

              <h2>5. Data Retention &amp; Deletion</h2>
              <p>
                We retain your account and synchronized finance data only while your account remains active.
                You may sign out at any time, clear local data from your device, revoke Google or Facebook access from your provider settings,
                or request complete permanent deletion of your account and cloud data following our
                <a href="/data-deletion">User Data Deletion Instructions</a>.
              </p>

              <h2>6. Contact Us</h2>
              <p>
                If you have questions about this Privacy Policy or your personal data, please contact us at
                <a href="mailto:{supportEmail}">{supportEmail}</a>.
              </p>
            </section>
            """;

        return HtmlPage("Privacy Policy — PocketBuddy", body);
    }

    [AcceptVerbs("GET", "HEAD")]
    [Route("/terms")]
    public ContentResult TermsOfService()
    {
        var supportEmail = GetSupportEmail();
        var body = $"""
            <div class="breadcrumb"><a href="/">&larr; PocketBuddy Home</a></div>
            <h1>Terms of Service</h1>
            <p class="meta">Effective &amp; Last Updated: {LastUpdated}</p>

            <section class="card">
              <h2>1. Acceptance of Terms</h2>
              <p>
                By installing or using the PocketBuddy mobile application or Cloud Sync service, you agree to these Terms of Service
                and our <a href="/privacy">Privacy Policy</a>.
              </p>

              <h2>2. Nature of the Service</h2>
              <p>
                PocketBuddy is a personal budgeting and expense-tracking tool provided for informational and personal organization purposes only.
                PocketBuddy is not a bank, payment processor, tax advisor, or licensed financial advisor.
              </p>

              <h2>3. User Accounts &amp; Responsibilities</h2>
              <ul>
                <li>You are responsible for maintaining the confidentiality of your account credentials and device access.</li>
                <li>You retain full ownership of all financial entries and notes you record in PocketBuddy.</li>
                <li>You agree not to misuse the API, attempt unauthorized access to other users&rsquo; data, or disrupt service availability.</li>
              </ul>

              <h2>4. Service Availability</h2>
              <p>
                Core expense-tracking features work offline on your device. Cloud Sync is provided on an &ldquo;as-is&rdquo; and
                &ldquo;as-available&rdquo; basis and may occasionally undergo maintenance or downtime.
              </p>

              <h2>5. Termination &amp; Data Deletion</h2>
              <p>
                You may stop using PocketBuddy at any time and request permanent removal of your account and cloud records via
                our <a href="/data-deletion">Data Deletion page</a>.
              </p>

              <h2>6. Contact</h2>
              <p>
                Questions regarding these Terms may be sent to <a href="mailto:{supportEmail}">{supportEmail}</a>.
              </p>
            </section>
            """;

        return HtmlPage("Terms of Service — PocketBuddy", body);
    }

    [AcceptVerbs("GET", "HEAD")]
    [Route("/data-deletion")]
    public ContentResult DataDeletion()
    {
        var supportEmail = GetSupportEmail();
        var body = $"""
            <div class="breadcrumb"><a href="/">&larr; PocketBuddy Home</a></div>
            <h1>User Data Deletion Instructions</h1>
            <p class="meta">Effective &amp; Last Updated: {LastUpdated}</p>

            <section class="card">
              <h2>How to Delete Your PocketBuddy Account &amp; Data</h2>
              <p>
                You can remove your data from PocketBuddy at any time — including accounts created via Email, Google Sign-In, or Facebook Login:
              </p>

              <ol>
                <li>
                  <strong>Remove local device data:</strong> Open Android <em>Settings &rarr; Apps &rarr; PocketBuddy &rarr; Storage &rarr; Clear Storage</em>,
                  or uninstall the PocketBuddy app.
                </li>
                <li>
                  <strong>Revoke Google or Facebook sign-in access (optional):</strong>
                  <ul>
                    <li><strong>Facebook:</strong> Go to <em>Facebook Settings &amp; Privacy &rarr; Settings &rarr; Apps and Websites</em>, select <strong>PocketBuddy</strong>, and click <strong>Remove</strong>.</li>
                    <li><strong>Google:</strong> Go to <em>Google Account &rarr; Security &rarr; Your connections to third-party apps &amp; services</em>, select <strong>PocketBuddy</strong>, and click <strong>Delete all connections</strong>.</li>
                  </ul>
                </li>
                <li>
                  <strong>Request permanent cloud data deletion:</strong> Send an email to
                  <a href="mailto:{supportEmail}?subject=PocketBuddy%20Data%20Deletion%20Request">{supportEmail}</a>
                  with the subject line <code>PocketBuddy Data Deletion Request</code> and include the email address associated with your PocketBuddy account.
                </li>
              </ol>

              <h2>What Gets Deleted</h2>
              <p>
                Within 7 business days of verifying your request, we permanently delete your user profile, linked Google/Facebook login identifiers,
                active refresh tokens, and all synchronized wallets, categories, transactions, receipt items, budgets, and keyword rules from our database.
              </p>
            </section>
            """;

        return HtmlPage("Data Deletion — PocketBuddy", body);
    }

    private string GetSupportEmail()
    {
        var configured = configuration["PublicLegal:SupportEmail"];
        var raw = string.IsNullOrWhiteSpace(configured) ? DefaultSupportEmail : configured.Trim();
        return WebUtility.HtmlEncode(raw);
    }

    private ContentResult HtmlPage(string title, string bodyHtml)
    {
        var encodedTitle = WebUtility.HtmlEncode(title);
        var html = $$"""
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <meta name="robots" content="index,follow" />
              <title>{{encodedTitle}}</title>
              <style>
                :root {
                  --bg: #f4faf6;
                  --card: #ffffff;
                  --ink: #12261d;
                  --muted: #4b6559;
                  --accent: #10b981;
                  --accent-dark: #059669;
                  --border: #dcece3;
                }
                * { box-sizing: border-box; }
                body {
                  margin: 0;
                  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
                  background: var(--bg);
                  color: var(--ink);
                  line-height: 1.65;
                }
                main {
                  max-width: 820px;
                  margin: 0 auto;
                  padding: 40px 20px 64px;
                }
                .hero {
                  background: var(--card);
                  border: 1px solid var(--border);
                  border-radius: 20px;
                  padding: 36px 32px;
                  margin-bottom: 24px;
                }
                .badge {
                  display: inline-block;
                  padding: 6px 12px;
                  border-radius: 999px;
                  background: #e6f7ef;
                  color: var(--accent-dark);
                  font-weight: 600;
                  font-size: 0.85rem;
                  margin-bottom: 14px;
                }
                h1 {
                  margin: 0 0 12px;
                  font-size: 2rem;
                  line-height: 1.25;
                }
                h2 {
                  margin: 24px 0 8px;
                  font-size: 1.15rem;
                  color: var(--ink);
                }
                .card h2:first-child { margin-top: 0; }
                .lead, .meta {
                  color: var(--muted);
                  margin: 0 0 20px;
                }
                .nav-links {
                  display: flex;
                  flex-wrap: wrap;
                  gap: 10px;
                }
                .btn {
                  display: inline-block;
                  padding: 10px 16px;
                  border-radius: 10px;
                  border: 1px solid var(--border);
                  background: #ffffff;
                  color: var(--ink);
                  text-decoration: none;
                  font-weight: 600;
                  font-size: 0.95rem;
                }
                .btn.primary {
                  background: var(--accent);
                  border-color: var(--accent);
                  color: #ffffff;
                }
                .grid {
                  display: grid;
                  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
                  gap: 16px;
                  margin-bottom: 24px;
                }
                .card {
                  background: var(--card);
                  border: 1px solid var(--border);
                  border-radius: 16px;
                  padding: 24px;
                }
                .breadcrumb {
                  margin-bottom: 14px;
                }
                a {
                  color: var(--accent-dark);
                }
                code {
                  background: #edf7f1;
                  padding: 2px 6px;
                  border-radius: 6px;
                  font-size: 0.9em;
                }
                footer {
                  margin-top: 32px;
                  text-align: center;
                  color: var(--muted);
                  font-size: 0.88rem;
                }
                footer a { margin: 0 8px; }
              </style>
            </head>
            <body>
              <main>
                {{bodyHtml}}
                <footer>
                  <span>&copy; 2026 PocketBuddy</span> &middot;
                  <a href="/">Home</a>
                  <a href="/privacy">Privacy Policy</a>
                  <a href="/terms">Terms of Service</a>
                  <a href="/data-deletion">Data Deletion</a>
                </footer>
              </main>
            </body>
            </html>
            """;

        return Content(html, "text/html; charset=utf-8");
    }
}
