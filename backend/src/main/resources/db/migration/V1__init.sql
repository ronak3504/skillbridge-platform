CREATE TABLE users (
    id            BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email         VARCHAR(190)  NOT NULL,
    password_hash VARCHAR(100)  NOT NULL,
    display_name  VARCHAR(80)   NOT NULL,
    bio           VARCHAR(1000) NOT NULL,
    timezone      VARCHAR(64)   NOT NULL,
    rating_sum    INT           NOT NULL DEFAULT 0,
    rating_count  INT           NOT NULL DEFAULT 0,
    created_at    DATETIME(6)   NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE skills (
    id   BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    slug VARCHAR(80) NOT NULL,
    name VARCHAR(60) NOT NULL,
    CONSTRAINT uk_skills_slug UNIQUE (slug)
);

CREATE TABLE user_skills (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    skill_id    BIGINT      NOT NULL,
    kind        VARCHAR(8)  NOT NULL,
    proficiency VARCHAR(16),
    CONSTRAINT uk_user_skills UNIQUE (user_id, kind, skill_id),
    CONSTRAINT fk_user_skills_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_skills_skill FOREIGN KEY (skill_id) REFERENCES skills (id)
);
-- Covers the matching join: "who teaches / wants this skill?"
CREATE INDEX ix_user_skills_match ON user_skills (skill_id, kind, user_id);

CREATE TABLE exchange_sessions (
    id                       BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    requester_id             BIGINT       NOT NULL,
    partner_id               BIGINT       NOT NULL,
    requester_teaches_id     BIGINT,
    partner_teaches_id       BIGINT,
    start_at                 DATETIME(6)  NOT NULL,
    end_at                   DATETIME(6)  NOT NULL,
    status                   VARCHAR(16)  NOT NULL,
    note                     VARCHAR(500) NOT NULL,
    created_at               DATETIME(6)  NOT NULL,
    version                  BIGINT       NOT NULL,
    CONSTRAINT fk_sessions_requester FOREIGN KEY (requester_id) REFERENCES users (id),
    CONSTRAINT fk_sessions_partner FOREIGN KEY (partner_id) REFERENCES users (id),
    CONSTRAINT fk_sessions_rskill FOREIGN KEY (requester_teaches_id) REFERENCES skills (id),
    CONSTRAINT fk_sessions_pskill FOREIGN KEY (partner_teaches_id) REFERENCES skills (id),
    CONSTRAINT ck_sessions_range CHECK (end_at > start_at)
);
CREATE INDEX ix_sessions_requester ON exchange_sessions (requester_id, status, start_at);
CREATE INDEX ix_sessions_partner ON exchange_sessions (partner_id, status, start_at);

CREATE TABLE chat_messages (
    id         BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    session_id BIGINT        NOT NULL,
    sender_id  BIGINT        NOT NULL,
    body       VARCHAR(1000) NOT NULL,
    sent_at    DATETIME(6)   NOT NULL,
    CONSTRAINT fk_chat_session FOREIGN KEY (session_id) REFERENCES exchange_sessions (id),
    CONSTRAINT fk_chat_sender FOREIGN KEY (sender_id) REFERENCES users (id)
);
CREATE INDEX ix_chat_session_time ON chat_messages (session_id, sent_at, id);

CREATE TABLE reviews (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    session_id  BIGINT       NOT NULL,
    reviewer_id BIGINT       NOT NULL,
    reviewee_id BIGINT       NOT NULL,
    rating      INT          NOT NULL,
    comment     VARCHAR(500) NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT uk_reviews_once UNIQUE (session_id, reviewer_id),
    CONSTRAINT fk_reviews_session FOREIGN KEY (session_id) REFERENCES exchange_sessions (id),
    CONSTRAINT fk_reviews_reviewer FOREIGN KEY (reviewer_id) REFERENCES users (id),
    CONSTRAINT fk_reviews_reviewee FOREIGN KEY (reviewee_id) REFERENCES users (id),
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5)
);
CREATE INDEX ix_reviews_reviewee ON reviews (reviewee_id, created_at);
