using System.ComponentModel.DataAnnotations;
using LogiTrack.TrackingDelivery.Domain;
using LogiTrack.TrackingDelivery.Tracking;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace LogiTrack.TrackingDelivery.Controllers;

public sealed class GpsPositionRequest
{
    [Required]
    public double? Latitude { get; init; }

    [Required]
    public double? Longitude { get; init; }

    [Required]
    public DateTimeOffset? MeasuredAtUtc { get; init; }
}

[ApiController]
[Route("api/tracking/{shipmentId:guid}")]
[Authorize]
public sealed class GpsPositionsController(GpsIngestionService gps) : ControllerBase
{
    [HttpPost("positions")]
    [Authorize(Policy = "driver")]
    public async Task<IActionResult> Record(
        Guid shipmentId, [FromBody] GpsPositionRequest request, CancellationToken cancellationToken)
    {
        var driverSubject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(driverSubject))
            return Forbid();

        GpsMeasurement measurement;
        try
        {
            measurement = new GpsMeasurement(
                new GpsCoordinates(request.Latitude!.Value, request.Longitude!.Value),
                request.MeasuredAtUtc!.Value);
        }
        catch (ArgumentException ex)
        {
            ModelState.AddModelError(ex.ParamName ?? "position", ex.Message);
            return ValidationProblem(ModelState);
        }

        GpsRecordResult result;
        try
        {
            result = await gps.RecordAsync(shipmentId, driverSubject, measurement, cancellationToken);
        }
        catch (ShipmentDependencyException)
        {
            return Problem(statusCode: StatusCodes.Status503ServiceUnavailable,
                title: "Affectation indisponible");
        }

        return result switch
        {
            GpsRecordResult.Recorded => NoContent(),
            GpsRecordResult.MissionNotActive => Problem(
                statusCode: StatusCodes.Status409Conflict, title: "Mission inactive"),
            GpsRecordResult.Forbidden => Forbid(),
            _ => Problem(statusCode: StatusCodes.Status409Conflict,
                title: "Position plus ancienne que la dernière mesure")
        };
    }

    [HttpGet("current")]
    [Authorize(Roles = "driver,client")]
    public async Task<IActionResult> Current(Guid shipmentId, CancellationToken cancellationToken)
    {
        var subject = User.FindFirst("sub")?.Value;
        if (string.IsNullOrWhiteSpace(subject))
            return Forbid();

        GpsCurrentResult current;
        try
        {
            current = await gps.GetCurrentAsync(
                shipmentId, subject, User.IsInRole("driver"), User.IsInRole("client"), cancellationToken);
        }
        catch (ShipmentDependencyException)
        {
            return Problem(statusCode: StatusCodes.Status503ServiceUnavailable,
                title: "Affectation indisponible");
        }

        return current.Status switch
        {
            GpsCurrentStatus.Found => Ok(new
            {
                latitude = current.Position!.Coordinates.Latitude,
                longitude = current.Position.Coordinates.Longitude,
                measuredAtUtc = current.Position.MeasuredAtUtc
            }),
            GpsCurrentStatus.NoPosition => NotFound(),
            GpsCurrentStatus.Forbidden => Forbid(),
            _ => Problem(statusCode: StatusCodes.Status409Conflict, title: "Mission inactive")
        };
    }
}
