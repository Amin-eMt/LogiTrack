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
[Route("api/tracking/{shipmentId:guid}/positions")]
[Authorize(Policy = "driver")]
public sealed class GpsPositionsController(GpsIngestionService gps) : ControllerBase
{
    [HttpPost]
    public IActionResult Record(Guid shipmentId, [FromBody] GpsPositionRequest request)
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

        return gps.Record(shipmentId, driverSubject, measurement) switch
        {
            GpsRecordResult.Recorded => NoContent(),
            GpsRecordResult.MissionNotActive => Problem(
                statusCode: StatusCodes.Status409Conflict, title: "Mission inactive"),
            GpsRecordResult.Forbidden => Forbid(),
            _ => Problem(statusCode: StatusCodes.Status409Conflict,
                title: "Position plus ancienne que la dernière mesure")
        };
    }
}
