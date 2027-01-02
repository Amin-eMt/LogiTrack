using LogiTrack.Authentication;
using LogiTrack.TrackingDelivery.Tracking;
using LogiTrack.TrackingDelivery.Hubs;
using Microsoft.AspNetCore.SignalR;

var builder = WebApplication.CreateBuilder(args);
builder.AddKeycloakAuthentication();
builder.Services.AddControllers();
builder.Services.AddProblemDetails();
builder.Services.AddSignalR();
builder.Services.AddHttpClient<IShipmentAssignmentClient, ShipmentAssignmentClient>(client =>
    client.Timeout = TimeSpan.FromSeconds(5));
builder.Services.AddSingleton<InMemoryMissionStore>();
builder.Services.AddSingleton<InMemoryGpsStore>();
builder.Services.AddSingleton<InMemoryDeliveryStore>();
builder.Services.AddSingleton<InMemoryIncidentStore>();
builder.Services.AddSingleton<PositionBroadcastSequencer>();
builder.Services.AddScoped<MissionStartService>();
builder.Services.AddSingleton<TransportStartedEventPublisher>();
builder.Services.AddScoped<GpsIngestionService>();
builder.Services.AddSingleton<TimeProvider>(TimeProvider.System);
builder.Services.AddScoped<DeliveryService>();
builder.Services.AddScoped<IncidentService>();
builder.Services.AddSingleton<IUserIdProvider, TrackingUserIdProvider>();
builder.Services.AddSingleton<ITrackingPositionPublisher, SignalRTrackingPositionPublisher>();

var app = builder.Build();
app.UseExceptionHandler();
app.UseStatusCodePages();
app.UseAuthentication();
app.UseAuthorization();

app.MapControllers();
app.MapHub<LogiTrack.TrackingDelivery.Hubs.TrackingHub>("/hubs/tracking").RequireAuthorization();
app.MapGet("/auth/check", () => Results.Ok(new { status = "authenticated" })).RequireAuthorization();
app.MapGet("/auth/check/driver", () => Results.Ok(new { status = "authorized" })).RequireAuthorization("driver");

app.Run();
