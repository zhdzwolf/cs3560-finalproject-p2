# Earthquake Feed Explorer

A browser-based catalog of earthquake observations from the USGS. Users can search by minimum magnitude or location text, sort results, and save or delete filter presets. A background Java process polls the USGS feed. RabbitMQ delivers the observations to a separate Java catalog and REST service.

Submission repository: [CS3560 Final Project Part 2](https://github.com/zhdzwolf/cs3560-finalproject-p2)

YouTube Video: [CS3560 Final Project - Parts 1 and 2](https://youtu.be/MoCNdRc_Cg0)

## Setup and demo

### Install Docker Desktop on Windows

1. Install Docker Desktop using either the standalone Windows installer or the Microsoft Store version. [Docker Desktop installation guide](https://docs.docker.com/desktop/setup/install/windows-install/)
2. In Start, search for **Turn Windows features on or off**, enable **Virtual Machine Platform**, and click **OK**. Restart Windows after enabling it. [Microsoft's Virtual Machine Platform instructions](https://learn.microsoft.com/en-us/windows/wsl/install-manual#step-3---enable-virtual-machine-feature)
3. After the restart, open PowerShell as Administrator and run the following command. Restart Windows again after WSL finishes installing. [Microsoft's WSL command reference](https://learn.microsoft.com/en-us/windows/wsl/basic-commands#install)

   ```powershell
   wsl --install --no-distribution
   ```

### Start RabbitMQ in Docker Desktop

1. Open Docker Desktop and wait for the Docker engine to start.
2. Open PowerShell and run this entire command as one line. It creates and starts the RabbitMQ container in the background. [Official RabbitMQ Docker image](https://hub.docker.com/_/rabbitmq)

   ```powershell
   docker run -d --name quake-rabbitmq -p 127.0.0.1:5672:5672 -p 127.0.0.1:15672:15672 -e RABBITMQ_DEFAULT_USER=quake -e RABBITMQ_DEFAULT_PASS=quake-local rabbitmq:4-management
   ```

3. Return to Docker Desktop and open **Containers**. Find **quake-rabbitmq** and click **Start** if it is stopped. On later sessions, start the existing container here.
4. Return to PowerShell and run the ping command. Wait for **Ping succeeded**. If the broker is still starting, wait a few seconds and retry. [RabbitMQ health checks](https://www.rabbitmq.com/docs/monitoring#health-checks)

   ```powershell
   docker exec quake-rabbitmq rabbitmq-diagnostics -q ping
   ```

You can also open [RabbitMQ Management](http://127.0.0.1:15672/) and sign in with the local account `quake` and password `quake-local`.

### Run the explorer in IntelliJ

1. Open this folder as a Maven project in IntelliJ IDEA. Use JDK 26 for the project SDK and the Maven runner.
2. Create separate run configurations for `org.example.quake.Main` and `org.example.quake.IngestionService`, with this folder as the working directory. In both, set the environment variable `RABBITMQ_URI` to `amqp://quake:quake-local@127.0.0.1:5672`. If you use a different queue, set the same `QUAKE_QUEUE` in both configurations.
3. Start `Main`, then start `IngestionService` while `Main` is still running. Wait for the ingestion console to report a successful publish and open <http://127.0.0.1:8081>.
4. Search and sort the catalog. Save a search, reload the page, reopen the saved search, and delete it. To observe queueing, stop the catalog process while an ingestion poll runs, then restart it.

A native RabbitMQ installation also works. The app defaults to `amqp://guest:guest@127.0.0.1:5672` for a local broker using the standard development account. [RabbitMQ Windows installation guide](https://www.rabbitmq.com/docs/install-windows)

### Terminal launch on Windows

Run the build once and use a separate terminal for each Java command. For the Docker configuration above, run this in each app terminal before starting Java:

```powershell
$env:RABBITMQ_URI = 'amqp://quake:quake-local@127.0.0.1:5672'
```

```powershell
mvn clean package dependency:copy-dependencies
java -cp "target/Final_Project_P2-1.0-SNAPSHOT.jar;target/dependency/*" org.example.quake.Main
java -cp "target/Final_Project_P2-1.0-SNAPSHOT.jar;target/dependency/*" org.example.quake.IngestionService
```

On macOS or Linux use `:` in place of `;` in the Java classpath. The catalog accepts an optional port and catalog path, defaulting to `8081` and `data/catalog.json`. The ingestion process accepts an optional polling interval in seconds. It runs immediately at startup, then waits 60 seconds between polls by default. The minimum interval is 60 seconds.

## Requirements and use cases

| Use case | Actor and expected behavior |
| --- | --- |
| UC1 Ingest observations | On a schedule, the ingestion service performs an HTTPS GET on the public USGS past-day feed, maps valid features, and publishes a versioned batch to RabbitMQ. |
| UC2 Index observations | The catalog service consumes batches, saves previously unseen events and newer revisions, and acknowledges messages after applying them. Duplicate or out-of-order updates leave current results consistent. |
| UC3 Search the catalog | A user searches by minimum magnitude or a case-insensitive location substring, then sorts by event time or magnitude. Results show magnitude, location, depth, and UTC event time. |
| UC4 Manage saved searches | A user names a set of filters, reopens it, or deletes it. Saved searches survive a catalog restart. |
| UC5 Recover from upstream interruptions | After a USGS request or publish failure, the ingestion service logs the failure and tries on the next poll. The catalog continues serving the last committed data. |

The catalog accumulates the valid observations it has seen since it first started. It does not mirror USGS deletions. The classroom deployment runs one catalog instance per queue and storage path, with a loopback browser interface and a local catalog file.

## REST API

| Method and route | Behavior |
| --- | --- |
| `GET /api/events` | Returns observations as JSON. Optional parameters are `minMagnitude`, `place`, `order` (`NEWEST` or `STRONGEST`), and `limit` (1–200, default 100). |
| `GET /api/searches` | Lists saved filters by name. |
| `POST /api/searches` | Stores the filter and returns 201 with its ID and a `Location` header. Send JSON such as `{"name":"California","minMagnitude":3,"place":"California","order":"NEWEST"}`. |
| `DELETE /api/searches/{id}` | Deletes a saved filter. Returns 204 for a successful deletion or 404 for an unknown ID. |

Try <http://127.0.0.1:8081/api/events?minMagnitude=4&order=STRONGEST>. Event timestamps in JSON are milliseconds since the Unix epoch.

## Architecture and UML

The ingestion process owns HTTP polling and translation from the [USGS GeoJSON feed](https://earthquake.usgs.gov/earthquakes/feed/v1.0/geojson.php). It sends JSON messages of type `earthquake-feed.v1` to the durable queue `quake-explorer.feed.v1` and awaits a publisher confirmation. RabbitMQ holds persistent messages until the catalog consumes them. The catalog process owns the search index, saved-search data, REST routes, and browser UI. It writes a snapshot before acknowledging a batch that changes the catalog. It rejects invalid messages and requeues a valid message after a storage failure.

This split keeps upstream polling off the HTTP request path. It also lets the two Java processes restart independently. The display can lag behind the upstream feed by a poll interval and queue-processing time. The broker and catalog files have independent responsibilities, and the producer never accesses the catalog file.

### UML class diagram

```mermaid
classDiagram
    class IngestionService
    class PollFeed
    class FeedSource {
        <<interface>>
    }
    class UsgsFeed
    class LoggingFeed
    class RabbitBroker
    class CatalogWeb
    class Catalog
    class CatalogRepository
    class Search
    IngestionService --> PollFeed : schedules
    PollFeed --> FeedSource : reads
    PollFeed ..> RabbitBroker : publishes via Publisher
    UsgsFeed ..|> FeedSource
    LoggingFeed ..|> FeedSource
    LoggingFeed --> FeedSource : wraps
    RabbitBroker --> Catalog : applies delivered batch
    CatalogWeb --> Catalog : queries and saves
    Catalog --> CatalogRepository : commits snapshots
    Catalog --> Search : filters and sorts
```

### UML sequence diagram for ingestion and search

```mermaid
sequenceDiagram
    participant Poll as PollFeed
    participant USGS
    participant Queue as RabbitMQ
    participant Catalog
    participant Disk as CatalogRepository
    participant REST as CatalogWeb
    actor User
    Poll->>USGS: GET past-day GeoJSON
    USGS-->>Poll: Feature collection
    Poll->>Queue: Publish versioned event batch
    Queue-->>Poll: Publisher confirmation
    Queue->>Catalog: Deliver batch
    Catalog->>Disk: Save new or revised observations
    Disk-->>Catalog: Snapshot saved
    Catalog-->>Queue: Acknowledge delivery
    User->>REST: GET /api/events
    REST->>Catalog: Filter and sort
    Catalog-->>REST: Matching observations
    REST-->>User: JSON response
```

## Design patterns

| Pattern | Where to look | Why it fits |
| --- | --- | --- |
| Adapter | [UsgsFeed](src/main/java/org/example/quake/UsgsFeed.java) | Handles USGS field names and GeoJSON coordinate order, exposing domain records to the application. |
| Decorator | [LoggingFeed](src/main/java/org/example/quake/LoggingFeed.java) | Measures feed read time and count while preserving the `FeedSource` interface. |
| Command | [PollFeed](src/main/java/org/example/quake/PollFeed.java) | Packages a single fetch-and-publish operation that both the scheduler and tests can execute. |
| Strategy | [Search.Order](src/main/java/org/example/quake/Search.java) | Encapsulates the interchangeable newest-first and strongest-first comparators. |
| Facade | [Catalog](src/main/java/org/example/quake/Catalog.java) | Gives HTTP and broker callers a focused interface for querying, saving, and applying data. |
| Repository | [CatalogRepository](src/main/java/org/example/quake/CatalogRepository.java) | Owns snapshot JSON and file replacement, keeping those details outside the catalog operations. |
| Producer–Consumer | [IngestionService](src/main/java/org/example/quake/IngestionService.java) and [RabbitBroker](src/main/java/org/example/quake/RabbitBroker.java) | Lets pollers publish independently of when the catalog can consume a batch. |
| Idempotent Receiver | [Catalog.apply](src/main/java/org/example/quake/Catalog.java) | Uses the USGS event ID and revision time to handle redelivery and older revisions. |

## Refactoring summary

| Before | After | Benefit |
| --- | --- | --- |
| The generated ingestion entry point placed feed reads, broker publishing, exception handling, and scheduling in one inline task. It obtained broker settings from the catalog entry point. | `PollFeed` encapsulates a poll. `LoggingFeed` adds read measurements. `BrokerSettings` supplies both processes with common configuration. `IngestionService` wires these parts together. | The command can be exercised with a stub publisher or a real broker using the same code path. The ingestion process has no dependency on the catalog entry point. |

## Tests

Run `mvn clean test` for unit and acceptance tests. `UsgsFeedTest`, `CatalogTest`, and `PollFeedTest` check transformation, search, restart, revision handling, and publish behavior. `ExplorerAcceptanceTest` exercises an HTTP USGS fixture and the real REST endpoints.

With the Docker broker running, use the same connection URI for `RabbitAcceptanceTest`. For a native broker, substitute its URI in the command below.

```powershell
$env:QUAKE_TEST_RABBITMQ_URI = 'amqp://quake:quake-local@127.0.0.1:5672'
mvn clean test
Remove-Item Env:QUAKE_TEST_RABBITMQ_URI
```

The broker test uses a temporary queue. It publishes the same fixture twice while the consumer is offline, starts the catalog consumer, and confirms that the REST endpoint returns one row per event.

## LLM-assisted development

Codex generated the Java implementation and tests and carried out the refactor. These are the project instructions used during the build, summarized without machine-specific paths.

1. Build the selected Earthquake Feed Explorer as a different application from the lending desk. Use Maven and IntelliJ, application sources in `src/main/java`, and JUnit Jupiter tests in `src/test/java`.
2. Call the public USGS feed, publish observations through RabbitMQ, and expose filtered events and saved searches through an original REST API. Show service boundaries, data ownership, and message flow.
3. Refactor the generation's inline polling code into a testable command and separate broker configuration. Document the patterns and demonstrate the final flow with unit and acceptance tests.

