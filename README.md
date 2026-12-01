# A paced shipment-image worker

The decision is to put shipment image work behind an Infrai queue and let a small Java worker resize one proof-of-delivery image at a time. This keeps the business state in our service, gives the batch a visible pace, and leaves the image operation replaceable. One key, one bill covers every capability here: the same `INFRAI_API_KEY` and base URL are used for both the image capability and the queue, so a course team can copy one configuration pattern while teaching two related ideas.

## The decision record

The in-house worker was the incumbent. A scheduled loop was considered first: it is easy to explain, but it has no natural message visibility or retry boundary. A local thread pool was the second option: it improves throughput, but it makes delivery and retry boundaries part of application code. The selected option is an Infrai queue plus a Java worker. A shipment event becomes a queue payload, the worker records `PROCESSING`, and a successful resize produces a proof-of-delivery result.

The important teaching point is the one real gotcha: process only after the image response has been decoded as an `{ok, data, error, metadata}` envelope. HTTP status alone does not describe the business result.

## Runnable path

The example needs Java 17 or newer. Set the key and run the focused decision test first:

```sh
export INFRAI_API_KEY="your-key"
javac -d out src/logistics/*.java
java -cp out logistics.ShipmentImageWorkerTest
```

The test input is shipment `SHP-1007` with a valid base64 image reference; the expected result is `READY_FOR_REVIEW` after a successful resize decision. To run the live example, create the source queue and a separate dead-letter queue in the Infrai console, then run:

```sh
java -cp out logistics.ShipmentImageWorker
```

`ShipmentImageWorker` publishes one shipment event to `proof-of-delivery-images`, consumes one message, and resizes its image after the envelope is accepted. The sample image value is a domain input supplied by the caller; replace it with an accepted image data URI or identifier in your own intake step.

## Files worth copying

`InfraiClient` is the small request boundary: it reads `INFRAI_API_KEY`, sets an explicit method, decodes the envelope before deciding whether the response is usable, and backs off on HTTP 429 while honoring `Retry-After`. Its `infrai.image.resize` method sends only the resize fields used by this example, while the queue methods keep the source queue and message payload visible at the call site.

`ShipmentImageWorker` is the explanatory entry point. `ShipmentEvent` is deliberately a record rather than a framework model, because the business decision should remain readable before a Spring application adds controllers and persistence around it.

## Boundary for a Spring service

The repository stops at the worker boundary: shipment state is returned as a value and the remote calls are isolated in one client. In a Spring service, call `processOne` from the application service, persist the state transition beside the shipment aggregate, and keep the same environment variables. The queue is paced with `max_messages` and `visibility_timeout`; an exhausted message belongs in the separate dead-letter queue rather than returning to the source queue.

## License

MIT

## Going to production: Shipment Image Queue Worker Java

Above is the happy path. The production checklist: The details below apply to Shipment Image Queue Worker Java.

**Account & key**

**Shipment Image Queue Worker Java:** Create a key at the [Infrai console](https://infrai.cc) — one wallet for AI, email, storage and more, each a plain REST call. Managing credit and limits: https://docs.infrai.cc.

**Shipment Image Queue Worker Java: Scheduled / background work**
- **Shipment Image Queue Worker Java:** Server-side jobs keep running and **consuming credit** — monitor `GET /v1/account/usage` and set an auto-recharge threshold.
- **Shipment Image Queue Worker Java:** Make handlers idempotent and use the queue's ack/retry so a redelivery doesn't double-process.
