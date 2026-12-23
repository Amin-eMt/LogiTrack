using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.SignalR;

namespace LogiTrack.TrackingDelivery.Hubs;

[Authorize(Roles = "driver,client")]
public sealed class TrackingHub : Hub
{
}
