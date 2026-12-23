using Microsoft.AspNetCore.SignalR;

namespace LogiTrack.TrackingDelivery.Hubs;

public sealed class TrackingUserIdProvider : IUserIdProvider
{
    public string? GetUserId(HubConnectionContext connection) =>
        connection.User?.FindFirst("sub")?.Value;
}
