using System.Security.Claims;
using System.Text.Json;
using Microsoft.AspNetCore.Authentication.JwtBearer;

namespace LogiTrack.Authentication;

public static class KeycloakAuthentication
{
    public static void AddKeycloakAuthentication(this WebApplicationBuilder builder)
    {
        var authority = builder.Configuration["Keycloak:Authority"];
        if (string.IsNullOrWhiteSpace(authority))
            throw new InvalidOperationException("Keycloak:Authority must be configured.");

        if (!Uri.TryCreate(authority, UriKind.Absolute, out var authorityUri) ||
            (authorityUri.Scheme != Uri.UriSchemeHttp && authorityUri.Scheme != Uri.UriSchemeHttps))
            throw new InvalidOperationException("Keycloak:Authority must be an absolute HTTP or HTTPS URL.");

        if (authorityUri.Scheme == Uri.UriSchemeHttp &&
            !(builder.Environment.IsDevelopment() && authorityUri.IsLoopback))
            throw new InvalidOperationException("Keycloak:Authority must use HTTPS outside local development.");

        var audience = builder.Configuration["Keycloak:Audience"];
        if (string.IsNullOrWhiteSpace(audience))
            throw new InvalidOperationException("Keycloak:Audience must be configured.");
        var validIssuers = builder.Configuration
            .GetSection("Keycloak:ValidIssuers")
            .Get<string[]>();

        builder.Services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme)
            .AddJwtBearer(options =>
            {
                options.Authority = authority;
                options.Audience = audience;
                options.RequireHttpsMetadata = authorityUri.Scheme == Uri.UriSchemeHttps;
                options.MapInboundClaims = false;
                options.IncludeErrorDetails = false;
                if (validIssuers is { Length: > 0 })
                    options.TokenValidationParameters.ValidIssuers = validIssuers;
                options.TokenValidationParameters.RoleClaimType = ClaimTypes.Role;
                options.Events = new JwtBearerEvents
                {
                    OnMessageReceived = context =>
                    {
                        // Browser WebSockets cannot set bearer headers; accept query tokens only for this hub.
                        if (!context.Request.Headers.ContainsKey("Authorization") &&
                            context.Request.Path.StartsWithSegments("/hubs/tracking") &&
                            context.Request.Query.TryGetValue("access_token", out var accessToken))
                        {
                            context.Token = accessToken.ToString();
                        }
                        return Task.CompletedTask;
                    },
                    OnTokenValidated = context =>
                    {
                        var realmAccess = context.Principal?.FindFirst("realm_access")?.Value;
                        if (realmAccess is null || context.Principal?.Identity is not ClaimsIdentity identity)
                            return Task.CompletedTask;

                        try
                        {
                            using var document = JsonDocument.Parse(realmAccess);
                            if (document.RootElement.ValueKind == JsonValueKind.Object &&
                                document.RootElement.TryGetProperty("roles", out var roles) &&
                                roles.ValueKind == JsonValueKind.Array)
                            {
                                foreach (var role in roles.EnumerateArray())
                                {
                                    if (role.ValueKind != JsonValueKind.String || role.GetString() is not { } name)
                                        continue;

                                    identity.AddClaim(new Claim(ClaimTypes.Role, name));

                                    // LogiTrack's validated account model uses one carrier account
                                    // for both offering transport and driving the assigned mission.
                                    var carrierIsDriver = name.Equals("carrier", StringComparison.OrdinalIgnoreCase) ||
                                        name.Equals("transporteur", StringComparison.OrdinalIgnoreCase);
                                    if (carrierIsDriver && !identity.HasClaim(ClaimTypes.Role, "driver"))
                                        identity.AddClaim(new Claim(ClaimTypes.Role, "driver"));
                                }
                            }
                        }
                        catch (JsonException)
                        {
                            context.Fail("Invalid realm role claim.");
                        }
                        return Task.CompletedTask;
                    }
                };
            });

        builder.Services.AddAuthorization(options =>
            options.AddPolicy("driver", policy => policy.RequireAuthenticatedUser().RequireRole("driver")));
    }
}
