# Lumina backend

Open this `prototype` folder in VS Code. The project uses Java 21 and the included Maven wrapper; a global Maven installation is unnecessary.

## Run in VS Code

- Press F5 and select **Run Lumina backend**. The entry point is `com.Lumina.PrototypeApplication`; repository interfaces and DTOs cannot run independently.
- Or choose **Terminal > Run Task > Lumina: run backend (Maven)**.
- Or open a new terminal and run `./mvnw.cmd spring-boot:run`.
- Press Ctrl+Shift+B to compile through Maven.

The local `.vscode` configuration points at `C:/Users/milto/.jdks/ms-21.0.12`. Update that path when using another machine. `.vscode` is ignored by Git.

PostgreSQL must be running with the database configured in `src/main/resources/application.properties`. Video operations also require MinIO and FFmpeg. The default HTTP port is 8080; stop another backend instance before starting this one.

## Course uploads and playback

The new frontend uses direct resumable multipart uploads, Kafka delivery, and bounded Java workers. See [Video pipeline setup and Java concurrency guide](docs/video-pipeline.md) for configuration, separate API/worker profiles, CORS, schema changes, and tests.

Use Java 21. If another IDE generated newer class files, run `./mvnw.cmd clean test` before starting the backend.

MinIO uses the existing Docker Compose setup at `C:/Projects/PSC/docker-compose.yml`. Start it with `docker compose -f C:/Projects/PSC/docker-compose.yml up -d minio`. Keep PostgreSQL running separately. The configured storage bucket is created on first upload; preserve the existing storage credentials and database settings.

Install both FFmpeg and ffprobe on the backend PATH, or set `FFMPEG_PATH` and `FFPROBE_PATH` to executable paths. Processing uses a durable Kafka outbox/inbox and database-backed worker claims. One FFmpeg pipeline produces encrypted HLS at source-appropriate resolutions and updates lesson duration/course totals. Conversion failures become `FAILED` with a retryable status. The application uses JPA schema updates locally for the new `videos.uploaded_by` and `videos.processing_error` columns.

| Endpoint | Purpose |
| --- | --- |
| `POST /api/v1/videos/init-upload` | Initialize a video, optionally bind `lessonId`; accepts filename, MIME type, and byte size. Returns video ID, object key, and a compatible presigned PUT URL. |
| `PUT /api/v1/videos/{id}/content` | Authenticated raw video upload through the backend, avoiding browser-to-MinIO CORS requirements. Send matching Content-Type and Content-Length. |
| `POST /api/v1/videos/{id}/confirm-upload` | Verify stored bytes/key and atomically create a durable processing job/outbox record. Optional objectKey must match the initialized key. Also retries FAILED conversions. |
| `GET /api/v1/videos/{id}` | Owner-only status: UPLOADING, PROCESSING, READY, or FAILED, with duration/error. |
| `DELETE /api/v1/videos/{id}` | Owner removes an upload; its lesson returns to draft. Processing uploads must finish first. |
| `POST /api/v1/courses/{id}/materials/upload` | Mentor multipart upload: file, title, optional description/lessonId, accessType (default ENROLLED), isDownloadable (default true). |
| `GET /api/v1/videos/{id}/hls/**` | Owner/admin/active-enrollment access to playlists, segments, and key. |
| `GET /api/v1/videos/{id}/preview/**` | Public HLS for published free-preview lessons in published courses. |
| `GET /api/v1/courses/{id}/access` | Current user's canManage/canLearn capabilities. |
| `GET /api/v1/courses/mentor/overview` | Current mentor's actual course, publication, lesson, and resource counts. |
| `POST /api/v1/courses/{id}/enroll` | Idempotent free-course enrollment. Paid courses require a completed purchase/existing enrollment. |
| `GET /api/v1/enrollments` | Current learner's active, nonexpired courses. |
| `GET /api/v1/auth/me` | Restore the authenticated user's profile and roles. |

Videos are limited to 2 GB; resources to 100 MB. Supported document formats are listed in the frontend README. Resource keys are scoped to the owning course. Draft lesson resources are hidden from learners. Signed material downloads expire after five minutes. HLS responses are not cached and every file/key request checks access. The legacy preview-manifest endpoint remains compatible.

Configure `app.cors.allowed-origins` as a comma-separated list for deployed frontend origins. Development defaults cover localhost/127.0.0.1 on ports 3000, 3200, and 3201. Multipart limits and the 1800-second conversion timeout can be adjusted in application properties.

Removed metadata does not automatically delete retained raw/HLS storage objects; storage retention/reconciliation is a separate operational task. Jobs are durable in PostgreSQL; Kafka delivers requests to a short-running inbox listener. Encoding runs in a bounded executor in the same JVM by default, or a separate worker deployment using the worker profile.

## Validation

`./mvnw.cmd test` runs ownership, publishing, persistence, upload-state, HLS-access, and content-controller regressions. PostgreSQL is required for the existing Spring integration tests. Browser end-to-end verification additionally requires Docker MinIO, FFmpeg, and the frontend.

## VS Code Lombok errors

Java extension `redhat.java` 1.57.0 has a reported Lombok regression that falsely flags generated constructors with **Flexible Constructor Bodies is only available with source level 25 and above** even when Maven builds successfully.

Use extension version 1.56.0 while this issue remains unresolved. After switching versions, run **Developer: Reload Window**. If old diagnostics remain, run **Java: Clean Java Language Server Workspace** and allow the restart and import to finish.

Upstream report: https://github.com/redhat-developer/vscode-java/issues/4521
