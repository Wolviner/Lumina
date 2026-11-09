# Academy administration

The new frontend portal is at `/admin`. Both HTTP rules and method-level authorization require an existing `ADMIN` role for `/api/v1/admin/**`. Public signup still cannot assign ADMIN. No account was promoted or seeded in the real application database by this change.

## Implemented admin areas

- Informative overview with real student/content totals, confirmed fee collections, outstanding fees, overdue accounts, unpublished assessments, seven-day event counts, upcoming sessions and recent activity.
- Searchable students, optional internal login IDs, batch assignment, initial passwords, editing, suspension, retirement/reactivation and email reset links. Privileged mentor/admin accounts cannot be suspended through student administration. Account status is checked for password authentication and on every JWT request. Suspension revokes existing sessions; reactivation does not revive pre-suspension tokens.
- Batches, member counts, renaming and guarded deletion. Reassign students/content before deleting a batch.
- Recordings, notes, library resources, updates, live classes, weekly timetable and exams. Shared controls include audience, private uploads, notifications and expiry. Empty batch selection means all students, including students without a batch. Specific-student targeting further narrows an exam audience.
- Bounded weekday repetition for classes/exams, up to 90 days. Occurrences are independent after creation.
- Separate question/answer attachments and release times; zero/absent marks; admin-only marks editing; result publication, per-exam ranking, weighted overall performance and assessment progress.
- Paginated event history with type/item filtering. Login events are now recorded. Newly added student endpoints support content-view tracking; existing production history is not imported. Existing student course pages are unchanged and are not retroactively instrumented for every resource interaction.
- Fee plans, next due date, offline receipt recording, payment history, balances and email reminders. Retired students' financial records remain accessible.
- In-app notifications, read/dismiss, preferences and optional durable publication email delivery.

The student interface proposal is in the frontend repository at `docs/student-view-proposal.md`. It has not been implemented. Recovery links intentionally cannot be rolled out until the proposed frontend `/reset-password` screen is approved and added.

## Storage and access

Academy recordings reuse multipart upload, Kafka/FFmpeg processing and encrypted HLS. They are uploaded without a course lesson; streaming checks academy targeting/expiry for every playlist, segment and key. Public previews of standalone academy recordings are forbidden. Admins can preview recordings; student access is through the academy API. The existing mentor-owned course workflow remains separate.

Documents/screenshots use private object storage. Attachment access first checks audience and release time, then issues a download URL with a maximum 60-second lifetime, shortened near item expiry. Use `storage.public-endpoint` when the storage hostname exposed to browsers differs from the server hostname. Retained storage objects are not automatically deleted with metadata.

## Configuration

Supply secrets through deployment environment variables; do not commit them:

```text
ACADEMY_FRONTEND_URL=https://your-frontend.example
ACADEMY_EMAIL_WEBHOOK_URL=https://your-email-adapter.example/send
ACADEMY_EMAIL_WEBHOOK_TOKEN=<server-only bearer credential>
ACADEMY_RAZORPAY_KEY_ID=<test key first>
ACADEMY_RAZORPAY_KEY_SECRET=<server-only secret>
ACADEMY_RAZORPAY_WEBHOOK_SECRET=<separate webhook secret>
```

Spring relaxed binding maps these variables to `academy.frontend-url`, `academy.email.webhook-url`, `academy.email.webhook-token`, `academy.razorpay.key-id`, `academy.razorpay.key-secret` and `academy.razorpay.webhook-secret`.

The HTTPS email adapter accepts JSON `{ "to": "...", "subject": "...", "text": "..." }`, authenticates the configured bearer token and must return a successful HTTP status only after accepting delivery. Publication email uses `Idempotency-Key: <outbox UUID>` and retries up to five times, five messages per one-minute poll. The adapter must deduplicate that key. Emails are queued only when configured; in-app notifications still work without email. Reset/reminder calls fail explicitly when delivery is unconfigured. Reset tokens are random, hashed at rest, single-use and expire after 30 minutes. Password resets invalidate older JWTs and older reset tokens.

Razorpay order creation is server-side in INR paise and is limited to the authenticated student's current fee balance. A callback signature is checked against the stored order ID; the server fetches the payment and requires matching order/amount/currency and `captured` status before recording credit. Callback/webhook confirmations lock the stored order and are idempotent. Pending checkout orders are reused on same-amount retries. An outstanding order can still be captured after an offline payment; keep that receipt for financial reconciliation rather than silently discarding real captured funds. Refund/credit allocation tools are outside this portal change.

Configure the Razorpay `payment.captured` webhook at:

```text
POST https://your-backend.example/api/v1/auth/razorpay/webhook
```

The raw request body is validated with `X-Razorpay-Signature` and the dedicated webhook secret. No Razorpay API secret is sent to the browser. Test capture, duplicate callbacks/webhooks, failed/abandoned checkout and network interruption in Razorpay test mode before enabling live keys. This work did not contact Razorpay with merchant credentials or make a payment. See [Razorpay integration](https://razorpay.com/docs/payments/server-integration/nodejs/integration-steps/) and [webhook validation](https://razorpay.com/docs/webhooks/validate-test/).

## Data model and rollout

New tables are prefixed `academy_`; users gain `academy_login_id`, `batch_id`, `credentials_changed_at` and `credentials_version`. Existing course, video, material, enrollment and password-reset entities are reused. Development already uses Hibernate `ddl-auto=update`. For environments with controlled migrations, review `admin-schema.sql` against the deployed baseline before applying it; this change does not apply a production migration or deploy anything.

All admin writes use the existing authenticated API client. Content/batch/fee plan forms use versions to detect stale edits. Offline payments are recorded against a locked balance. Retirement preserves identities and history rather than reusing login IDs.

## Validation

Frontend: `npm test -- --watchAll=false --runInBand` and `npm run build`.

Backend targeted checks:

```text
./mvnw.cmd -Dtest=AcademyServiceTest,AdminControllerTest,AcademyStorageTest,AcademySessionTest,AcademyPersistenceTest,VideoStreamServiceTest,ContentAccessServiceTest,VideoUploadServiceTest test
```

`AcademyPersistenceTest` connects only to localhost PostgreSQL and uses the separate `academy_admin_qa_20261110` schema. Its data writes roll back. It does not use existing public tables or production-site data. Local visual QA uses an untracked synthetic fixture server, never a production session.
