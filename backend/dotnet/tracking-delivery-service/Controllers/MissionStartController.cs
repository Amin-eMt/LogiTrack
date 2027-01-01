using LogiTrack.TrackingDelivery.Tracking;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace LogiTrack.TrackingDelivery.Controllers;

[ApiController]
[Route("api/tracking/{shipmentId:guid}/start")]
[Authorize(Policy = "driver")]
public sealed class MissionStartController(
    MissionStartService missions,
    IShipmentAssignmentClient assignments,
    TransportStartedEventPublisher events) : ControllerBase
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
            MissionStartResult.Started or MissionStartResult.AlreadyStarted => await PublishAndRespond(),
            MissionStartResult.NotFound => NotFound(),
            MissionStartResult.Forbidden => Forbid(),
            _ => Conflict()
        };

        async Task<IActionResult> PublishAndRespond()
        {
            try
            {
                var assignment = await assignments.FindAsync(shipmentId, cancellationToken);
                if (assignment is null) return NotFound();
                await events.PublishAsync(assignment, cancellationToken);
                return NoContent();
            }
            catch (ShipmentDependencyException)
            {
                return StatusCode(StatusCodes.Status503ServiceUnavailable);
            }
            catch (Exception) when (!cancellationToken.IsCancellationRequested)
            {
                return StatusCode(StatusCodes.Status503ServiceUnavailable);
            }
        }
    }
}
