using LogiTrack.TrackingDelivery.Domain;
using LogiTrack.TrackingDelivery.Hubs;
using Microsoft.AspNetCore.SignalR;

namespace LogiTrack.TrackingDelivery.Tracking;

public interface ITrackingPositionPublisher
{
    Task PublishAsync(Guid shipmentId, string driverUserId, string? clientUserId,
        GpsMeasurement measurement, CancellationToken cancellationToken);
}

public sealed class SignalRTrackingPositionPublisher(
    IHubContext<TrackingHub> hub, PositionBroadcastSequencer sequencer)
    : ITrackingPositionPublisher
{
    public Task PublishAsync(Guid shipmentId, string driverUserId, string? clientUserId,
        GpsMeasurement measurement, CancellationToken cancellationToken)
    {
        var recipients = new[] { driverUserId, clientUserId }
            .Where(subject => !string.IsNullOrWhiteSpace(subject))
            .Distinct(StringComparer.Ordinal)
            .ToArray();
        return sequencer.PublishIfNewerAsync(shipmentId, measurement.MeasuredAtUtc,
            () => hub.Clients.Users(recipients!).SendCoreAsync("PositionUpdated",
                [new
                {
                    shipmentId,
                    latitude = measurement.Coordinates.Latitude,
                    longitude = measurement.Coordinates.Longitude,
                    measuredAtUtc = measurement.MeasuredAtUtc
                }], cancellationToken), cancellationToken);
    }
}
