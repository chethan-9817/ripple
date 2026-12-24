# Mesh

Own discovery, connections, routing, forwarding, acknowledgements and retries.
Treat payloads as opaque bytes. Keep encryption and application message parsing outside this module.

Keep routing and packet tests in `commonTest`. Isolate Android Nearby Connections in `androidMain` and desktop IPC in `jvmMain`.

Run `./gradlew :mesh:assemble :mesh:jvmTest :mesh:testAndroidHostTest`.
