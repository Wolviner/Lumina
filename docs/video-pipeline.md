# Video upload and processing

## Flow

```text
React upload manager → direct multipart PUTs → S3-compatible storage
              ↓ completion request
API: verify stored size + save PROCESSING video and PENDING job in one transaction
              ↓ durable outbox publisher
Kafka: video.processing.requested (key=videoId, value=jobId; no video bytes)
              ↓ short listener transaction
PostgreSQL job becomes QUEUED
              ↓ bounded Java executor
FFmpeg: decode once, generate encrypted HLS renditions
              ↓ fenced completion transaction
Save variants/key/manifest, mark READY, update totals, publish eligible course
```

Kafka acknowledges job delivery into the durable inbox. It does not wait through video encoding. PostgreSQL retains processing ownership and retry state, so long FFmpeg jobs cannot exhaust Kafka's poll interval. Kafka partition count controls inbox consumption; encoding concurrency is controlled independently by worker configuration.

## Local setup

Use Java 21, PostgreSQL, FFmpeg/ffprobe, and the existing frontend dependencies. Preserve your existing local application.properties and frontend .env. Additional defaults are tracked in `src/main/resources/application-video.properties` and loaded by the application entry point.

From `C:/Projects/PSC`, start storage and Kafka:

```powershell
docker compose up -d minio kafka
```

Run `./mvnw.cmd spring-boot:run` from the backend directory. Default mode runs API, Kafka listener, outbox, and worker in one JVM. Start the frontend with `npm start` in `my-app`.

The local Compose broker is single-node plaintext infrastructure for development. Configure replication, authentication, and TLS for a deployed Kafka cluster; `KAFKA_REPLICATION_FACTOR` defaults to 1 locally. Both API and worker require the same PostgreSQL database, storage, and Kafka cluster. Never configure tests against a production database.

## Separate API and worker processes

Use the same compiled application and codebase, with separate processes:

```powershell
# Terminal 1: HTTP API and outbox, no encoding
./mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=api'

# Terminal 2: inbox listener, durable job poller, encoding executor
./mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=worker'
```

The worker profile binds its HTTP server to 127.0.0.1:8181. Its HTTP port is unnecessary for the upload flow and should not be exposed publicly. Use `WORKER_PORT` for multiple workers on one machine. When deploying containers, configure the bind address only if a private health endpoint is needed. The worker still shares the same Spring build, so it currently loads the usual web/security configuration.

Processes on one server still share CPU/RAM. Put workers on separate compute when API latency or encoding backlog justifies it. Use CPU/memory limits when colocating them. Keep storage and worker compute in the same region.

| Setting | Default | Meaning |
| --- | --- | --- |
| `VIDEO_WORKER_CONCURRENCY` | 1 | Maximum simultaneously executing video jobs per JVM |
| `FFMPEG_THREADS` | 2 | FFmpeg encoder thread count per rendition, also used for decoding/filter configuration |
| `FFMPEG_PRESET` | fast | Encoding speed/compression tradeoff |
| `media.processing-timeout-seconds` | 1800 | Deadline checked during processing |
| `storage.request-timeout-seconds` | 300 | Storage HTTP call timeout; individual reads/writes also have 60-second timeouts |
| `KAFKA_BOOTSTRAP_SERVERS` | localhost:9092 | Use kafka:19092 for clients inside the Compose network |
| `storage.public-endpoint` | storage.endpoint | Browser-reachable storage origin used to sign part URLs |
| `VIDEO_WORKER_ENABLED` | true | Worker/inbox role; api profile explicitly disables it |
| `VIDEO_PIPELINE_ENABLED` | true | Disable external pipeline activity in ordinary integration tests |

Start with one video job. Benchmark one versus two jobs before increasing concurrency. Multiple renditions each have encoder threads, so `concurrency × FFMPEG_THREADS` is not a complete bound on total FFmpeg threads. Virtual threads do not add CPU capacity for encoding.

## Direct uploads and CORS

The browser divides files into 16 MiB parts. One shared limiter allows four active storage requests across at most two active files. Parts retry independently with backoff and freshly signed URLs. A 90-second inactivity watchdog resets with upload progress, so slow transfers are not cut off by an absolute part-duration limit. File bodies use bare Axios without the application's bearer token.

Configure storage CORS for the frontend's exact origins and PUT requests. The Compose MinIO environment includes local origins; recreate an existing container after changing it. For AWS S3, adapt `src/main/resources/storage-cors.json` to deployed origins and apply it using `aws s3api put-bucket-cors --bucket YOUR_BUCKET --cors-configuration file://PATH_TO_JSON`. CORS is bucket configuration; Spring's CORS settings do not configure storage.

`storage.endpoint` must be reachable by the backend; `storage.public-endpoint` must be reachable by the browser. Sign with the correct hostname; changing a signed URL's hostname afterwards invalidates it. Use HTTPS in deployment. Storage credentials remain server-side. API ownership checks scope initialization, status, signing, completion, and removal to the mentor. The server lists the parts and verifies their numbers/sizes instead of trusting a client-submitted completion list. Storage transport integrity is used; the app does not compute a whole-file cryptographic digest.

| Endpoint | Purpose |
| --- | --- |
| POST `/api/v1/videos/multipart/init` | Accept filename, MIME type, byte size, optional lessonId; return session/video metadata |
| GET `/api/v1/videos/{id}/multipart` | Resume metadata and completed part numbers from storage |
| POST `/api/v1/videos/{id}/multipart/parts/{number}` | Owner obtains a fresh signed part URL |
| POST `/api/v1/videos/{id}/multipart/complete` | Complete the verified parts and create the durable processing job; returns 202 |
| POST `/api/v1/videos/{id}/confirm-upload` | Legacy completion and explicit retry of failed conversions |
| DELETE `/api/v1/videos/{id}` | Abort incomplete multipart session and remove metadata; processing videos must finish first |
| POST `/api/v1/courses/{id}/import-videos` | Atomically create/reuse lessons from a reviewed folder manifest |
| PATCH `/api/v1/courses/{id}/publish` | Publish now if all lesson videos are ready; otherwise persist publishWhenReady |
| DELETE `/api/v1/courses/{id}/publish-request` | Cancel pending automatic publication |

The legacy whole-file API remains for older clients; the new frontend uses multipart endpoints.

When upgrading, stop the previous application/encoding processes before starting this version. Legacy PROCESSING videos without a durable job ID are backfilled into the new outbox automatically.

## Frontend behavior

Existing courses already supported editing. The overview now explicitly labels the action **Edit course**. Use **Course details → Save changes** or edit lesson titles/preview flags in **Lessons & videos**. Course updates retain optimistic version checking; reloading saved details discards local form edits.

For bulk videos: create/save a course, open **Lessons & videos**, select a folder, review titles/order, then choose **Create lessons and upload**. The import includes videos only; the review reports skipped non-video files. Documents remain a separate resource workflow. Natural filename sorting determines lesson order; existing relative paths reuse their lesson IDs on reimport. There is no new section entity: nested folders remain paths in the manifest.

Choose **Publish when ready** after importing. The backend checks every current lesson, publishes the lessons and course together, and clears the pending request. A failed or missing video keeps publication pending. Existing published lessons stay available when adding new draft lessons to an already published course. Archiving, removing a video, deleting a lesson, or explicitly canceling clears pending publication.

The upload manager sits above page routes. Its tray survives in-app navigation. Pause/retry operates on transfers; FFmpeg runs on the server. Session metadata is stored per account in localStorage, while File objects stay in memory. After reload, select the same file to resume missing parts. If storage already has the complete file, retry can finalize without reselecting. Server status continues after closing the browser once transfer finishes. Closing the tab, logout, sleep, or browser suspension can interrupt local transfers. The unload warning covers active video transfers. Multi-tab uploads can repeat part transfers, but the server serializes completion and deduplicates job creation.

Resource/document uploads still use the existing editor-scoped upload flow; keep that editor open until document transfer finishes. Folder import does not automatically upload resources or infer free previews.

## Concurrency and recovery: Java learning guide

* `VideoWorkerConfig`: fixed-size `ThreadPoolTaskExecutor`, zero in-memory task queue, and rejection/backpressure. Additional jobs stay in PostgreSQL. A separate scheduled executor renews leases, so an occupied encoding thread cannot starve its heartbeat.
* `VideoJobs.claim`: short `FOR UPDATE SKIP LOCKED` transaction. Two workers cannot acquire the same available row. Claims expire after 90 seconds and renew every 20 seconds. Crash recovery assigns a fresh UUID token and increments the attempt count.
* `VideoProcessingService`: immutable `ProcessingTask` input crosses the executor boundary. JPA entities and HTTP security contexts do not cross threads. `AtomicBoolean` safely communicates lease loss from the heartbeat thread to the processing thread.
* `FFmpegService`: one decoding/filter graph creates all eligible renditions. Subprocess waiting checks interruption, lease ownership, and deadlines. Every attempt writes under a separate job/token storage prefix.
* `VideoProcessingFinalizer`: course → video → job lock ordering serializes publication, totals, and video removal. The token and unexpired lease must match before any playback metadata changes. Late workers cannot overwrite newer attempts or mark them failed.
* `VideoOutbox`: job creation and PROCESSING state commit together. A pending outbox record republishes after 60 seconds without acceptance. Duplicate Kafka deliveries are harmless because the inbox transitions only PENDING → QUEUED.

Processing failures retry from the durable database queue, with bounded attempts and backoff. After three attempts the job/video becomes FAILED; a mentor can explicitly retry. Failed Kafka inbox handling uses bounded retries and the `.DLT` topic. Kafka transactions cannot make FFmpeg or S3 side effects exactly once; attempt isolation and fenced database finalization provide safe retry behavior.

Useful exercises: run concurrency=1 and 2 against representative videos; inspect `video-worker-*` and `video-lease-heartbeat` threads; stop a worker mid-encode and observe lease reclamation; deliver the same job ID twice; compare total throughput and API latency. Measure upload Mbps, queue wait, source duration versus encode duration, CPU/RAM, and retry rate before deciding on more threads or machines.

## Database and retention

The existing application uses Hibernate `ddl-auto=update` locally. New columns are added to videos, lessons, and courses, plus the video_jobs table. Default-false column definitions support existing rows. For deployments using schema validation, apply the accompanying `video-pipeline-schema.sql` through your migration process before rollout; the project still needs a complete schema baseline before switching all tables to Flyway-only management.

Incomplete multipart uploads consume storage until aborted or expired by bucket lifecycle rules. Configure storage lifecycle cleanup for abandoned multipart sessions. Raw sources, failed-attempt HLS output, and terminal job rows are retained for recovery/inspection; set retention policies before sustained production use. Retained stale outputs are never selected for playback.

## Validation

Run Java 21 `./mvnw.cmd clean test` against an isolated PostgreSQL test database. Ordinary integration tests disable external pipeline activity; `VideoKafkaIntegrationTest` starts its own embedded Kafka broker and exercises outbox → inbox → worker → finalizer. `VideoPipelinePersistenceTest` exercises real database locking, duplicate confirmation, lease reclamation, and concurrent publication/totals. `FFmpegServiceTest` invokes real FFmpeg/ffprobe to verify encrypted, multiple-rendition output; it skips if FFmpeg is unavailable. Mockito loads as a Java agent via Maven to avoid self-attach restrictions.

Frontend: `npm test -- --watchAll=false --runInBand` and `npm run build`. Regression tests cover editor navigation during transfer, resuming missing parts, per-part retry, recovery after storage completion, duplicate starts, course editing/version submission, and deferred publication.

If an IDE writes newer bytecode into `target/classes` during Java 21 checks, isolate Maven output with `./mvnw.cmd -Dlumina.build.directory=target/qa clean test`. This leaves the normal IDE output directory alone.

References: [Kafka consumer polling](https://kafka.apache.org/41/javadoc/org/apache/kafka/clients/consumer/KafkaConsumer.html), [PostgreSQL SKIP LOCKED](https://www.postgresql.org/docs/current/sql-select.html), [S3 multipart upload](https://docs.aws.amazon.com/AmazonS3/latest/userguide/mpuoverview.html).
