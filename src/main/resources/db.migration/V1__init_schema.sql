CREATE TABLE visits (
                        visit_id        UUID PRIMARY KEY,
                        store_id        VARCHAR(64) NOT NULL,
                        rep_id          VARCHAR(64) NOT NULL,
                        captured_at     TIMESTAMPTZ NOT NULL,
                        visit_date      DATE NOT NULL,
                        payload_sha256  CHAR(64) NOT NULL,
                        photo_count     INTEGER NOT NULL DEFAULT 0,
                        q1_answered     BOOLEAN NOT NULL DEFAULT FALSE,
                        q1_is_yes       BOOLEAN NOT NULL DEFAULT FALSE,
                        status          VARCHAR(16) NOT NULL DEFAULT 'RECEIVED',
                        analysis_score  DOUBLE PRECISION,
                        analysed_at     TIMESTAMPTZ,
                        created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                        CONSTRAINT chk_visits_status CHECK (status IN ('RECEIVED', 'ANALYSED')),
                        CONSTRAINT chk_visits_photo_count CHECK (photo_count >= 0)
);

CREATE TABLE visit_photos (
                              visit_id    UUID NOT NULL REFERENCES visits (visit_id) ON DELETE CASCADE,
                              photo_id    VARCHAR(128) NOT NULL,
                              size_bytes  BIGINT NOT NULL,
                              sha256      CHAR(64) NOT NULL,
                              PRIMARY KEY (visit_id, photo_id),
                              CONSTRAINT chk_visit_photos_size CHECK (size_bytes > 0)
);

CREATE TABLE visit_answers (
                               visit_id     UUID NOT NULL REFERENCES visits (visit_id) ON DELETE CASCADE,
                               question_id  VARCHAR(64) NOT NULL,
                               answer_value TEXT NOT NULL,
                               PRIMARY KEY (visit_id, question_id)
);
