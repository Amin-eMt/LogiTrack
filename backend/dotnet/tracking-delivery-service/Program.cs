using LogiTrack.Authentication;
using LogiTrack.TrackingDelivery.Tracking;

var builder = WebApplication.CreateBuilder(args);
builder.AddKeycloakAuthentication();
builder.Services.AddControllers();
builder.Services.AddHttpClient<IShipmentAssignmentClient, ShipmentAssignmentClient>(client =>
    client.Timeout = TimeSpan.FromSeconds(5));
builder.Services.AddSingleton<InMemoryMissionStore>();
builder.Services.AddSingleton<InMemoryGpsStore>();
builder.Services.AddScoped<MissionStartService>();
builder.Services.AddScoped<GpsIngestionService>();

var app = builder.Build();
app.UseAuthentication();
app.UseAuthorization();

app.MapControllers();
app.MapGet("/auth/check", () => Results.Ok(new { status = "authenticated" })).RequireAuthorization();
app.MapGet("/auth/check/driver", () => Results.Ok(new { status = "authorized" })).RequireAuthorization("driver");

app.Run();
