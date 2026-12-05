-- Studies, H2 version of ../migrations/V5__studies.sql.
CREATE TABLE studies (
    id          VARCHAR(36)  NOT NULL,
    owner_id    BIGINT       NOT NULL,
    name        VARCHAR(200) NOT NULL,
    kind        VARCHAR(16)  NOT NULL,
    batch_id    VARCHAR(36)  NULL,
    definition  JSON         NOT NULL,
    created_at  TIMESTAMP(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_studies_owner FOREIGN KEY (owner_id) REFERENCES app_users (id),
    CONSTRAINT fk_studies_batch FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE SET NULL,
    CONSTRAINT ck_studies_kind CHECK (kind IN ('SCALING', 'COMPLEXITY'))
);
CREATE INDEX ix_studies_owner_created ON studies (owner_id, created_at);
CREATE INDEX ix_studies_created ON studies (created_at);
