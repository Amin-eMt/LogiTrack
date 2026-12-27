using System.Collections.Concurrent;

namespace LogiTrack.TrackingDelivery.Tracking;

public sealed class PositionBroadcastSequencer
{
    private sealed class ShipmentState
    {
        public SemaphoreSlim Gate { get; } = new(1, 1);
        public DateTimeOffset? LastPublishedAtUtc { get; set; }
    }

    private readonly ConcurrentDictionary<Guid, ShipmentState> states = new();

    public async Task PublishIfNewerAsync(Guid shipmentId, DateTimeOffset measuredAtUtc,
        Func<Task> publish, CancellationToken cancellationToken)
    {
        var state = states.GetOrAdd(shipmentId, _ => new ShipmentState());
        await state.Gate.WaitAsync(cancellationToken);
        try
        {
            if (state.LastPublishedAtUtc is not null && measuredAtUtc <= state.LastPublishedAtUtc)
                return;

            await publish();
            state.LastPublishedAtUtc = measuredAtUtc;
        }
        finally
        {
            state.Gate.Release();
        }
    }
}
