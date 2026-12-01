package logistics;

public final class ShipmentImageWorker {
    private static final String SAMPLE_IMAGE =
            "{\"base64\":\"R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==\"}";

    enum State { RECEIVED, PROCESSING, READY_FOR_REVIEW }

    record ShipmentEvent(String shipmentId, String proofImage, State state) {
        ShipmentEvent processing() { return new ShipmentEvent(shipmentId, proofImage, State.PROCESSING); }
        ShipmentEvent ready() { return new ShipmentEvent(shipmentId, proofImage, State.READY_FOR_REVIEW); }
    }

    private final InfraiClient client;
    private final String queue;

    public ShipmentImageWorker(InfraiClient client, String queue) {
        this.client = client;
        this.queue = queue;
    }

    ShipmentEvent processOne(ShipmentEvent event) throws Exception {
        ShipmentEvent processing = event.processing();
        String result = client.resize(processing.proofImage(), 1600, 1200);
        return afterResize(processing, result);
    }

    static ShipmentEvent afterResize(ShipmentEvent processing, String envelope) {
        if (!envelope.contains("\"ok\":true")) {
            throw new IllegalStateException("resize envelope was not accepted");
        }
        return processing.ready();
    }

    private void publish(ShipmentEvent event) throws Exception {
        String payload = "{\"jobId\":\"" + event.shipmentId() + "\",\"shipmentId\":\"" + event.shipmentId()
                + "\",\"proofImage\":" + event.proofImage() + "}";
        client.publish(queue, payload);
    }

    public static void main(String[] args) throws Exception {
        InfraiClient client = new InfraiClient();
        ShipmentImageWorker worker = new ShipmentImageWorker(client, "proof-of-delivery-images");
        worker.publish(new ShipmentEvent("SHP-1007", SAMPLE_IMAGE, State.RECEIVED));
        String consumed = client.consume(worker.queue);
        if (consumed == null || consumed.isBlank()) {
            throw new IllegalStateException("queue response was empty");
        }
        String payload = field(consumed, "payload");
        if (payload == null) {
            throw new IllegalStateException("consumed message had no payload");
        }
        String shipmentId = field(payload, "shipmentId");
        String proofImage = field(payload, "proofImage");
        if (shipmentId == null || proofImage == null) {
            throw new IllegalStateException("consumed shipment payload was incomplete");
        }
        if (!proofImage.startsWith("{")) {
            proofImage = "{\"base64\":\"" + proofImage + "\"}";
        }
        ShipmentEvent processed = worker.processOne(new ShipmentEvent(shipmentId, proofImage, State.RECEIVED));
        System.out.println("Processed " + processed.shipmentId() + " -> " + processed.state() + ".");
    }

    private static String field(String json, String name) {
        String marker = "\"" + name + "\":";
        int start = json.indexOf(marker);
        if (start < 0) return null;
        start += marker.length();
        if (start < json.length() && json.charAt(start) == '{') {
            int depth = 0;
            int end = -1;
            for (int i = start; i < json.length(); i++) {
                if (json.charAt(i) == '{') depth++;
                if (json.charAt(i) == '}' && --depth == 0) {
                    end = i;
                    break;
                }
            }
            return end < 0 ? null : json.substring(start, end + 1);
        }
        if (start < json.length() && json.charAt(start) == '"') start++;
        int end = json.indexOf('"', start);
        return end < 0 ? null : json.substring(start, end);
    }
}
