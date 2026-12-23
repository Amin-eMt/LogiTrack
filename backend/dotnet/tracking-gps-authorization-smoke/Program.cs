using LogiTrack.TrackingDelivery.Domain;
using LogiTrack.TrackingDelivery.Tracking;

var shipmentId = Guid.NewGuid();
const string driver = "driver-original";
const string client = "client-owner";
var missions = new InMemoryMissionStore();
var positions = new InMemoryGpsStore();
var assignmentClient = new MutableAssignmentClient
{
    Assignment = new ShipmentAssignment(shipmentId, driver, "ASSIGNED", client)
};
var gps = new GpsIngestionService(missions, positions, assignmentClient);
var measuredAt = DateTimeOffset.UtcNow;
var measurement = new GpsMeasurement(new GpsCoordinates(33.9716, -6.8498), measuredAt);

Assert(missions.Start(shipmentId, driver) == MissionStartResult.Started, "mission start");
Assert((await gps.GetCurrentAsync(shipmentId, driver, true, false, CancellationToken.None)).Status
    == GpsCurrentStatus.NoPosition, "current before first GPS");
Assert(await gps.RecordAsync(shipmentId, driver, measurement, CancellationToken.None)
    == GpsRecordResult.Recorded, "assigned driver");
var current = await gps.GetCurrentAsync(shipmentId, driver, true, false, CancellationToken.None);
Assert(current.Status == GpsCurrentStatus.Found && current.Position == measurement,
    "current returns the latest GPS");
Assert((await gps.GetCurrentAsync(shipmentId, client, false, true, CancellationToken.None)).Status
    == GpsCurrentStatus.Found, "owner client reads current GPS");
Assert((await gps.GetCurrentAsync(shipmentId, client, false, false, CancellationToken.None)).Status
    == GpsCurrentStatus.Forbidden, "owner without client role cannot read GPS");
Assert((await gps.GetCurrentAsync(shipmentId, "client-other", false, true, CancellationToken.None)).Status
    == GpsCurrentStatus.Forbidden, "other client cannot read current GPS");
Assert((await gps.GetCurrentAsync(shipmentId, "driver-other", true, false, CancellationToken.None)).Status
    == GpsCurrentStatus.Forbidden, "other driver cannot read current GPS");

assignmentClient.Assignment = new ShipmentAssignment(shipmentId, "driver-new", "ASSIGNED", client);
Assert(await gps.RecordAsync(shipmentId, driver,
    new GpsMeasurement(measurement.Coordinates, measuredAt.AddMinutes(1)), CancellationToken.None)
    == GpsRecordResult.Forbidden, "old driver after reassignment");
Assert((await gps.GetCurrentAsync(shipmentId, driver, true, false, CancellationToken.None)).Status
    == GpsCurrentStatus.MissionNotActive, "old mission cannot be read after reassignment");
Assert((await gps.GetCurrentAsync(shipmentId, client, false, true, CancellationToken.None)).Status
    == GpsCurrentStatus.MissionNotActive, "client cannot read stale mission after reassignment");

assignmentClient.Assignment = new ShipmentAssignment(shipmentId, driver, "CANCELLED", client);
Assert(await gps.RecordAsync(shipmentId, driver,
    new GpsMeasurement(measurement.Coordinates, measuredAt.AddMinutes(1)), CancellationToken.None)
    == GpsRecordResult.MissionNotActive, "shipment no longer assigned");

assignmentClient.Unavailable = true;
try
{
    await gps.RecordAsync(shipmentId, driver,
        new GpsMeasurement(measurement.Coordinates, measuredAt.AddMinutes(1)), CancellationToken.None);
    throw new Exception("Unavailable Shipment must reject GPS.");
}
catch (ShipmentDependencyException)
{
    Console.WriteLine("Shipment unavailable: GPS rejected");
}
try
{
    await gps.GetCurrentAsync(shipmentId, driver, true, false, CancellationToken.None);
    throw new Exception("Unavailable Shipment must reject current GPS read.");
}
catch (ShipmentDependencyException)
{
    Console.WriteLine("Shipment unavailable: current GPS read rejected");
}

assignmentClient.Unavailable = false;
assignmentClient.Assignment = new ShipmentAssignment(shipmentId, driver, "ASSIGNED", client);
Assert(await gps.RecordAsync(shipmentId, driver,
    new GpsMeasurement(measurement.Coordinates, measuredAt.AddMinutes(1)), CancellationToken.None)
    == GpsRecordResult.Recorded, "rejected positions were not saved");

Console.WriteLine("GPS assignment smoke passed.");

static void Assert(bool condition, string scenario)
{
    if (!condition)
        throw new Exception($"GPS assignment smoke failed: {scenario}");
    Console.WriteLine($"{scenario}: passed");
}

sealed class MutableAssignmentClient : IShipmentAssignmentClient
{
    public ShipmentAssignment? Assignment { get; set; }
    public bool Unavailable { get; set; }

    public Task<ShipmentAssignment?> FindAsync(Guid shipmentId, CancellationToken cancellationToken)
    {
        if (Unavailable)
            throw new ShipmentDependencyException("Shipment unavailable in smoke test.");
        return Task.FromResult(Assignment);
    }
}
