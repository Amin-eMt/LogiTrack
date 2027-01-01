using LogiTrack.Authentication;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using System.Text.Json;

var builder = WebApplication.CreateBuilder(args);
builder.AddKeycloakAuthentication();
var authority = builder.Configuration["Keycloak:Authority"]!;
var validIssuers = builder.Configuration
    .GetSection("Keycloak:ValidIssuers")
    .Get<string[]>();
var internalAudience = builder.Configuration["Keycloak:InternalShipmentAudience"];
if (string.IsNullOrWhiteSpace(internalAudience))
    throw new InvalidOperationException("Keycloak:InternalShipmentAudience must be configured.");
var fleetAudience = builder.Configuration["Keycloak:FleetAudience"];
if (string.IsNullOrWhiteSpace(fleetAudience))
    throw new InvalidOperationException("Keycloak:FleetAudience must be configured.");
builder.Services.AddAuthentication().AddJwtBearer("shipment-audience", options =>
{
    options.Authority = authority;
    options.Audience = internalAudience;
    options.RequireHttpsMetadata = new Uri(authority).Scheme == Uri.UriSchemeHttps;
    options.MapInboundClaims = false;
    options.IncludeErrorDetails = false;
    if (validIssuers is { Length: > 0 })
        options.TokenValidationParameters.ValidIssuers = validIssuers;
});
builder.Services.AddAuthentication().AddJwtBearer("fleet-audience", options =>
{
    options.Authority = authority;
    options.Audience = fleetAudience;
    options.RequireHttpsMetadata = new Uri(authority).Scheme == Uri.UriSchemeHttps;
    options.MapInboundClaims = false;
    options.IncludeErrorDetails = false;
    if (validIssuers is { Length: > 0 })
        options.TokenValidationParameters.ValidIssuers = validIssuers;
});
builder.Services.AddAuthorization(options =>
{
    options.AddPolicy("shipment-audience", policy =>
    {
        policy.AuthenticationSchemes.Add("shipment-audience");
        policy.RequireAuthenticatedUser();
    });
    options.AddPolicy("fleet-audience", policy =>
    {
        policy.AuthenticationSchemes.Add("fleet-audience");
        policy.RequireAuthenticatedUser();
    });
    options.AddPolicy("fleet-admin", policy =>
    {
        policy.AuthenticationSchemes.Add("fleet-audience");
        policy.RequireAuthenticatedUser();
        policy.RequireAssertion(context =>
        {
            var realmAccess = context.User.FindFirst("realm_access")?.Value;
            if (realmAccess is null) return false;
            try
            {
                using var json = JsonDocument.Parse(realmAccess);
                return json.RootElement.TryGetProperty("roles", out var roles) &&
                    roles.ValueKind == JsonValueKind.Array &&
                    roles.EnumerateArray().Any(role => role.ValueKind == JsonValueKind.String &&
                        (string.Equals(role.GetString(), "admin", StringComparison.OrdinalIgnoreCase) ||
                         string.Equals(role.GetString(), "administrateur", StringComparison.OrdinalIgnoreCase)));

            }
            catch (JsonException) { return false; }
        });
    });
    options.AddPolicy("tracking-service", policy =>
    {
        policy.AuthenticationSchemes.Add("shipment-audience");
        policy.RequireAuthenticatedUser();
        policy.RequireAssertion(context =>
        {
            var realmAccess = context.User.FindFirst("realm_access")?.Value;
            if (realmAccess is null) return false;
            try
            {
                using var json = JsonDocument.Parse(realmAccess);
                return json.RootElement.TryGetProperty("roles", out var roles) &&
                    roles.ValueKind == JsonValueKind.Array &&
                    roles.EnumerateArray().Any(role =>
                        role.ValueKind == JsonValueKind.String && role.GetString() == "tracking-service");
            }
            catch (JsonException) { return false; }
        });
    });
});
if (builder.Environment.IsDevelopment())
{
    builder.Services.AddCors(options => options.AddPolicy("local-web", policy =>
        policy.WithOrigins("http://localhost:4200", "http://localhost:4201", "http://localhost:5173")
            .AllowAnyHeader()
            .AllowAnyMethod()));
}
builder.Services.AddReverseProxy()
    .LoadFromConfig(builder.Configuration.GetSection("ReverseProxy"));
builder.Services.AddProblemDetails();

var app = builder.Build();
app.UseExceptionHandler();
app.UseStatusCodePages();
if (app.Environment.IsDevelopment()) app.UseCors("local-web");
app.UseAuthentication();
app.UseAuthorization();

app.MapGet("/health", () => Results.Ok(new { status = "healthy" }));
app.MapGet("/auth/check", () => Results.Ok(new { status = "authenticated" })).RequireAuthorization();
app.MapReverseProxy();

app.Run();
