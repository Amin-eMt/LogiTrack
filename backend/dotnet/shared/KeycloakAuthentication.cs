using System.Security.Claims;
using System.Text.Json;
using Microsoft.AspNetCore.Authentication.JwtBearer;

namespace LogiTrack.Authentication;

public static class KeycloakAuthentication
{
    public static void AddKeycloakAuthentication(this WebApplicationBuilder builder)
    {
        var authority = builder.Configuration["Keycloak:Authority"]
            ?? throw new InvalidOperationException("Keycloak:Authority must be configured.");
        var audience = builder.Configuration["Keycloak:Audience"]
            ?? throw new InvalidOperationException("Keycloak:Audience must be configured.");
        var authorityUri = new Uri(authority, UriKind.Absolute);
        var localDevelopment = builder.Environment.IsDevelopment() && authorityUri.IsLoopback;

        builder.Services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme)
            .AddJwtBearer(options =>
            {
                options.Authority = authority;
                options.Audience = audience;
                options.RequireHttpsMetadata = !localDevelopment;
                options.MapInboundClaims = false;
                options.IncludeErrorDetails = false;
                options.TokenValidationParameters.RoleClaimType = ClaimTypes.Role;
                options.Events = new JwtBearerEvents
                {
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
                                    if (role.ValueKind == JsonValueKind.String && role.GetString() is { } name)
                                        identity.AddClaim(new Claim(ClaimTypes.Role, name));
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
