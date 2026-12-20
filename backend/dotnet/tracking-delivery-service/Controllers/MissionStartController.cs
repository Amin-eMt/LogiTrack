using LogiTrack.TrackingDelivery.Tracking;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace LogiTrack.TrackingDelivery.Controllers;

[ApiController]
[Route("api/tracking/{shipmentId:guid}/start")]
[Authorize(Policy = "driver")]
public sealed class MissionStartController(MissionStartService missions) : ControllerBase
{
    [HttpPost]
    public async Task<IActionResult> Start(Guid shipmentId, CancellationToken cancellationToken)
    {
        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();

        MissionStartResult result;
        try
        {
            result = await missions.StartAsync(shipmentId, subject, cancellationToken);
        }
        catch (ShipmentDependencyException)
        {
            return StatusCode(StatusCodes.Status503ServiceUnavailable);
        }

        return result switch
        {
            MissionStartResult.Started or MissionStartResult.AlreadyStarted => NoContent(),
            MissionStartResult.NotFound => NotFound(),
            MissionStartResult.Forbidden => Forbid(),
            _ => Conflict()
        };
    }
}
