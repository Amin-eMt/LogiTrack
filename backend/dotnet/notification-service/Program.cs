using LogiTrack.Authentication;

var builder = WebApplication.CreateBuilder(args);
builder.AddKeycloakAuthentication();
builder.Services.AddControllers();

var app = builder.Build();
app.UseAuthentication();
app.UseAuthorization();

app.MapControllers();
app.MapGet("/auth/check", () => Results.Ok(new { status = "authenticated" })).RequireAuthorization();
app.MapGet("/auth/check/driver", () => Results.Ok(new { status = "authorized" })).RequireAuthorization("driver");

app.Run();
