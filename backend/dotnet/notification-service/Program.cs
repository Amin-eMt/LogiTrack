using LogiTrack.Authentication;
using LogiTrack.NotificationService.Notifications;

var builder = WebApplication.CreateBuilder(args);
builder.AddKeycloakAuthentication();
builder.Services.AddControllers();
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddSingleton<InMemoryNotificationStore>();
builder.Services.AddSingleton<ShipmentAssignedNotificationHandler>();
builder.Services.AddHostedService<RabbitMqNotificationConsumer>();

var app = builder.Build();
app.UseAuthentication();
app.UseAuthorization();

app.MapControllers();
app.MapGet("/auth/check", () => Results.Ok(new { status = "authenticated" })).RequireAuthorization();
app.MapGet("/auth/check/driver", () => Results.Ok(new { status = "authorized" })).RequireAuthorization("driver");

app.Run();
