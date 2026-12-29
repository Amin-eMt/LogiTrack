using System.Text.Json;
using LogiTrack.TrackingDelivery.Domain;
using LogiTrack.TrackingDelivery.Tracking;
using Microsoft.Extensions.Logging.Abstractions;

var id = Guid.NewGuid();
// Same JSON shape returned by Java's internal assignment endpoint.
var json = JsonSerializer.Serialize(new {
    shipmentId = id, driverUserId = "carrier-owner", status = "ASSIGNED", clientUserId = "client-owner"
});
var assignment = JsonSerializer.Deserialize<ShipmentAssignment>(json,
    new JsonSerializerOptions(JsonSerializerDefaults.Web))!;
var client = new FixedAssignmentClient(assignment);
var sessions = new InMemoryMissionStore();
var start = new MissionStartService(client, sessions);
var publisher = new RecordingPublisher();
var gps = new GpsIngestionService(sessions, new InMemoryGpsStore(), client, publisher,
    NullLogger<GpsIngestionService>.Instance);
var ct = CancellationToken.None;
var position = new GpsMeasurement(new GpsCoordinates(33.97, -6.85), DateTimeOffset.UtcNow);

Check(await start.StartAsync(id, "carrier-other", ct) == MissionStartResult.Forbidden,
    "other carrier cannot start");
Check(sessions.GetActiveDriver(id) is null, "rejected start creates no session");
Check(await start.StartAsync(id, "carrier-owner", ct) == MissionStartResult.Started,
    "assigned carrier starts");
Check(await gps.RecordAsync(id, "carrier-other", position, ct) == GpsRecordResult.Forbidden,
    "other carrier cannot send GPS");
Check(publisher.Count == 0, "rejected GPS is not broadcast");
Check(await gps.RecordAsync(id, "carrier-owner", position, ct) == GpsRecordResult.Recorded,
    "assigned carrier sends GPS");
Check(publisher.Count == 1, "assigned GPS broadcast once");
client.Assignment = assignment with { Status = "CANCELLED" };
Check(await gps.RecordAsync(id, "carrier-owner",
    new GpsMeasurement(position.Coordinates, position.MeasuredAtUtc.AddMinutes(1)), ct) == GpsRecordResult.MissionNotActive,
    "cancelled shipment rejects GPS");
Console.WriteLine("Carrier identity smoke passed.");

static void Check(bool condition, string scenario)
{
    if (!condition) throw new Exception("Failed: " + scenario);
    Console.WriteLine(scenario + ": passed");
}

sealed class FixedAssignmentClient(ShipmentAssignment assignment) : IShipmentAssignmentClient
{
    public ShipmentAssignment Assignment { get; set; } = assignment;
    public Task<ShipmentAssignment?> FindAsync(Guid shipmentId, CancellationToken cancellationToken) =>
        Task.FromResult<ShipmentAssignment?>(Assignment.ShipmentId == shipmentId ? Assignment : null);
}

sealed class RecordingPublisher : ITrackingPositionPublisher
{
    public int Count { get; private set; }
    public Task PublishAsync(Guid shipmentId, string driverUserId, string? clientUserId,
        GpsMeasurement measurement, CancellationToken cancellationToken)
    {
        Count++;
        return Task.CompletedTask;
    }
}
