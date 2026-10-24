# Content API

Content controllers, services, and repositories are under `com.Lumina.*.content`.
Responses follow the existing course API: response DTOs, `PagedResponse` for paginated lists,
and `ApiResponse.error` for errors. POST returns 201 and DELETE returns 204.
Send `Authorization: Bearer <token>` for protected requests.

| Resource | Collection route | Operations | Access |
| --- | --- | --- | --- |
| Courses | `/api/v1/courses` | GET list, POST create; GET/PUT/DELETE `/{id}` | Published reads are public; writes require the owning mentor |
| Categories | `/api/v1/categories` | GET list, POST create; GET/PUT/DELETE `/{id}` | Public reads; ADMIN writes |
| Tags | `/api/v1/tags` | GET list, POST create; GET/PUT/DELETE `/{id}` | Public reads; ADMIN writes |
| Lessons | `/api/v1/courses/{courseId}/lessons` | GET list, POST create; GET/PUT/DELETE `/{lessonId}` | Public published curriculum; owning mentor writes |
| Materials | `/api/v1/courses/{courseId}/materials` | GET list, POST create; GET/PUT/DELETE `/{id}`; GET `/{id}/download` | Public metadata; enrolled material details/downloads require active enrollment; owning mentor writes |
| Announcements | `/api/v1/courses/{courseId}/announcements` | GET list, POST create; GET/PUT/DELETE `/{id}` | Active enrollment required for reads; owning mentor writes |

Course owners and admins can read draft content and enrolled content. Admin status does not
grant ownership of another mentor's content for writes. Free materials require a visible
course. Expired enrollments cannot access enrolled resources.

## Course lifecycle and search

- `GET /api/v1/courses/search` supports `query`, `categoryId`, `levels`, `minPrice`,
  `maxPrice`, `mentorId`, and `language`. Public searches always select published courses.
- `GET /api/v1/courses/slug/{slug}` retrieves course details.
- `PATCH /api/v1/courses/{id}/publish` and `/archive` change publication status.
- `GET /api/v1/courses/mentor/my-courses` includes the mentor's drafts.
- `GET /api/v1/courses/admin/all` includes all non-deleted courses by default;
  `status` and `isPublished` can narrow this list.
- Lists accept zero-based `page` and positive `size`, capped at 100. Courses accept
  `sort=createdAt,desc` (also `updatedAt`, `publishedAt`, `title`, `price`,
  `totalLessons`, `totalDurationSeconds`, with `asc` or `desc`). Category/tag lists
  sort by name; announcements sort pinned first, then newest.
- Course updates retain the existing partial-update behavior. Send the last response's
  `version` to reject stale edits with 409. Category IDs and tag IDs must exist.
- Course deletion is soft and preserves lessons and learning history. Deleted course
  slugs remain reserved. Categories/tags referenced by courses cannot be deleted.

## Example request bodies

Create a category (ADMIN):

```json
{"name":"Programming","slug":"programming","displayOrder":0}
```

Create a tag (ADMIN):

```json
{"name":"Java","slug":"java"}
```

Create a course (MENTOR):

```json
{"title":"Java Basics","description":"Learn Java fundamentals","level":"BEGINNER","price":0,"currency":"USD","language":"en"}
```

Create or replace a lesson:

```json
{"title":"Introduction","description":"Getting started","position":0,"isFreePreview":true,"status":"DRAFT"}
```

Use the existing video upload endpoints to obtain `videoId`, then include it in the
lesson request. Publishing a lesson requires its video to be READY. An attached video
cannot be assigned to a different lesson. Lesson writes refresh course lesson counts
and duration totals. Deleting a lesson retains its materials as course-wide resources;
existing learning-history references may prevent deletion with 409.

Register a material after uploading the file to storage:

```json
{"title":"Exercise guide","fileType":"PDF","bucketName":"courses","objectKey":"materials/guide.pdf","accessType":"ENROLLED","isDownloadable":true}
```

An optional `lessonId` must belong to the same course. Supported `fileType` values are
PDF, ZIP, CODE, AUDIO, DOCUMENT, OTHER; `accessType` is FREE or ENROLLED. Material
responses omit storage keys. The download endpoint returns `{ "url": "...",
"expiresInSeconds": 300 }`; it checks enrollment and `isDownloadable` before signing
the URL. This endpoint requires MinIO. Material upload itself uses the storage workflow.

Create or replace an announcement:

```json
{"title":"Welcome","content":"Start with the introduction lesson","isPinned":true}
```

Lesson, material, category, tag, and announcement PUT bodies replace editable fields;
include required fields just as for POST. Missing resources return 404, invalid requests
400, denied access 403, and lifecycle/uniqueness conflicts 409.

## Verification

Run `./mvnw.cmd test` using Java 21. Unit/controller tests cover validation, pagination,
visibility, ownership, stale updates, material access, and lesson references. The
application context and transactional persistence tests require the configured PostgreSQL
database. Persistence test records roll back after each test; MinIO calls are mocked
in download tests.
