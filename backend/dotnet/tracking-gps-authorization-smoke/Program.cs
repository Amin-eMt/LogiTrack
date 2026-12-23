using LogiTrack.TrackingDelivery.Domain;
using LogiTrack.TrackingDelivery.Tracking;

var shipmentId = Guid.NewGuid();
const string driver = "driver-original";
var missions = new InMemoryMissionStore();
var positions = new InMemoryGpsStore();
var assignmentClient = new MutableAssignmentClient
{
    Assignment = new ShipmentAssignment(shipmentId, driver, "ASSIGNED")
};
var gps = new GpsIngestionService(missions, positions, assignmentClient);
var measuredAt = DateTimeOffset.UtcNow;
var measurement = new GpsMeasurement(new GpsCoordinates(33.9716, -6.8498), measuredAt);

Assert(missions.Start(shipmentId, driver) == MissionStartResult.Started, "mission start");
Assert(await gps.RecordAsync(shipmentId, driver, measurement, CancellationToken.None)
    == GpsRecordResult.Recorded, "assigned driver");

assignmentClient.Assignment = new ShipmentAssignment(shipmentId, "driver-new", "ASSIGNED");
Assert(await gps.RecordAsync(shipmentId, driver,
    new GpsMeasurement(measurement.Coordinates, measuredAt.AddMinutes(1)), CancellationToken.None)
    == GpsRecordResult.Forbidden, "old driver after reassignment");

assignmentClient.Assignment = new ShipmentAssignment(shipmentId, driver, "CANCELLED");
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

assignmentClient.Unavailable = false;
assignmentClient.Assignment = new ShipmentAssignment(shipmentId, driver, "ASSIGNED");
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
