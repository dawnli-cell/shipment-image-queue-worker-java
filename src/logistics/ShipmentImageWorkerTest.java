package logistics;

public final class ShipmentImageWorkerTest {
    public static void main(String[] args) throws Exception {
        ShipmentImageWorker.ShipmentEvent input = new ShipmentImageWorker.ShipmentEvent(
                "SHP-1007",
                "{\"base64\":\"iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=\"}",
                ShipmentImageWorker.State.RECEIVED);
        ShipmentImageWorker.ShipmentEvent expected = ShipmentImageWorker.afterResize(
                input.processing(), "{\"ok\":true,\"data\":{}}");
        if (expected.state() != ShipmentImageWorker.State.READY_FOR_REVIEW) {
            throw new AssertionError("a processed proof file must be ready for review");
        }
        if (!expected.shipmentId().equals("SHP-1007")) {
            throw new AssertionError("the shipment identity must survive the state transition");
        }
        System.out.println("PASS: SHP-1007 -> READY_FOR_REVIEW");
    }
}
