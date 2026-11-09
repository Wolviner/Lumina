-- Additive academy migration. Review against the deployed baseline before applying.
-- Use the application schema in search_path. Do not run after Hibernate has already created these tables.
BEGIN;
ALTER TABLE users ADD COLUMN IF NOT EXISTS academy_login_id varchar(30);
ALTER TABLE users ADD COLUMN IF NOT EXISTS batch_id uuid;
ALTER TABLE users ADD COLUMN IF NOT EXISTS credentials_changed_at timestamptz;
ALTER TABLE users ADD COLUMN IF NOT EXISTS credentials_version bigint NOT NULL DEFAULT 0;
CREATE UNIQUE INDEX IF NOT EXISTS academy_users_login_id ON users(academy_login_id);

CREATE TABLE academy_activity (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone,
    post_id uuid,
    title character varying(300),
    type character varying(255) NOT NULL,
    user_id uuid NOT NULL,
    user_name character varying(255) NOT NULL
);

CREATE TABLE academy_assets (
    id uuid NOT NULL,
    content_type character varying(255),
    filename character varying(255) NOT NULL,
    object_key character varying(255) NOT NULL,
    size_bytes bigint NOT NULL,
    uploaded_by uuid NOT NULL
);

CREATE TABLE academy_batches (
    id uuid NOT NULL,
    name character varying(100) NOT NULL,
    version bigint
);

CREATE TABLE academy_email_outbox (
    id uuid NOT NULL,
    attempts integer NOT NULL,
    body character varying(12000) NOT NULL,
    created_at timestamp(6) with time zone,
    recipient character varying(255) NOT NULL,
    sent boolean NOT NULL,
    subject character varying(250) NOT NULL
);

CREATE TABLE academy_fee_accounts (
    student_id uuid NOT NULL,
    next_due date,
    total numeric(12,2) NOT NULL,
    version bigint
);

CREATE TABLE academy_fee_payments (
    id uuid NOT NULL,
    amount numeric(12,2) NOT NULL,
    confirmed boolean NOT NULL,
    created_at timestamp(6) with time zone,
    gateway_order_id character varying(255),
    gateway_payment_id character varying(255),
    method character varying(255),
    reference character varying(200),
    student_id uuid NOT NULL
);

CREATE TABLE academy_marks (
    id uuid NOT NULL,
    exam_id uuid NOT NULL,
    marks numeric(8,2),
    student_id uuid NOT NULL
);

CREATE TABLE academy_muted_categories (
    academy_preference_user_id uuid NOT NULL,
    muted character varying(255)
);

CREATE TABLE academy_notices (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone,
    post_id uuid,
    read boolean NOT NULL,
    title character varying(255),
    type character varying(255),
    user_id uuid NOT NULL
);

CREATE TABLE academy_post_batches (
    academy_post_id uuid NOT NULL,
    batch_ids uuid
);

CREATE TABLE academy_post_students (
    academy_post_id uuid NOT NULL,
    student_ids uuid
);

CREATE TABLE academy_posts (
    id uuid NOT NULL,
    answer_asset_id uuid,
    answer_release_at timestamp(6) with time zone,
    asset_id uuid,
    available_until timestamp(6) with time zone,
    cancelled boolean NOT NULL,
    category character varying(80),
    created_at timestamp(6) with time zone,
    date date,
    description character varying(10000),
    kind character varying(255) NOT NULL,
    link character varying(1500),
    mode character varying(255),
    question_release_at timestamp(6) with time zone,
    results_published boolean NOT NULL,
    series_id uuid,
    starts_at timestamp(6) with time zone,
    subject character varying(120),
    "time" time(0) without time zone,
    title character varying(200) NOT NULL,
    total_marks integer,
    version bigint,
    video_id uuid,
    weekday integer,
    CONSTRAINT academy_posts_kind_check CHECK (((kind)::text = ANY ((ARRAY['RECORDING'::character varying, 'NOTE'::character varying, 'LIBRARY'::character varying, 'UPDATE'::character varying, 'LIVE_CLASS'::character varying, 'TIMETABLE'::character varying, 'EXAM'::character varying])::text[])))
);

CREATE TABLE academy_preferences (
    user_id uuid NOT NULL
);

ALTER TABLE ONLY academy_activity
    ADD CONSTRAINT academy_activity_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academy_assets
    ADD CONSTRAINT academy_assets_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academy_batches
    ADD CONSTRAINT academy_batches_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academy_email_outbox
    ADD CONSTRAINT academy_email_outbox_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academy_fee_accounts
    ADD CONSTRAINT academy_fee_accounts_pkey PRIMARY KEY (student_id);

ALTER TABLE ONLY academy_fee_payments
    ADD CONSTRAINT academy_fee_payments_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academy_marks
    ADD CONSTRAINT academy_marks_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academy_notices
    ADD CONSTRAINT academy_notices_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academy_posts
    ADD CONSTRAINT academy_posts_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academy_preferences
    ADD CONSTRAINT academy_preferences_pkey PRIMARY KEY (user_id);

ALTER TABLE ONLY academy_fee_payments
    ADD CONSTRAINT uk7tcyd2xhpfbx2r9o3yd7qi9o4 UNIQUE (gateway_order_id);

ALTER TABLE ONLY academy_batches
    ADD CONSTRAINT uknqnf7x03q4h34xl38cqj819hq UNIQUE (name);

ALTER TABLE ONLY academy_fee_payments
    ADD CONSTRAINT uknw2oavewgkfr70hcmbyq1jou4 UNIQUE (gateway_payment_id);

ALTER TABLE ONLY academy_marks
    ADD CONSTRAINT ukpf446l8e5so0ff2yvc6iahe6d UNIQUE (exam_id, student_id);

CREATE INDEX idx_academy_activity_time ON academy_activity USING btree (created_at);

CREATE INDEX idx_academy_post_kind ON academy_posts USING btree (kind);

ALTER TABLE ONLY academy_post_batches
    ADD CONSTRAINT fk2297q49qgqbtlxtk31kevhrs3 FOREIGN KEY (academy_post_id) REFERENCES academy_posts(id);

ALTER TABLE ONLY academy_post_students
    ADD CONSTRAINT fk2scduw97cr25co3yo6mu5xsg8 FOREIGN KEY (academy_post_id) REFERENCES academy_posts(id);

ALTER TABLE ONLY academy_muted_categories
    ADD CONSTRAINT fkqx0qiugyxm5ow6vy59xc1xaua FOREIGN KEY (academy_preference_user_id) REFERENCES academy_preferences(user_id);
COMMIT;
