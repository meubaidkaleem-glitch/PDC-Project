-- Studies (docs/studies.md): a scaling or complexity study runs as a batch of experiments; the study keeps its
-- definition (which experiment measures which level or size) so that it can be analysed as one.
CREATE TABLE studies (
    id          CHAR(36)     NOT NULL,
    owner_id    BIGINT       NOT NULL,
    name        VARCHAR(200) NOT NULL,
    kind        VARCHAR(16)  NOT NULL,
    batch_id    CHAR(36)     NULL COMMENT 'the batch that runs the study; NULL if it was deleted',
    definition  JSON         NOT NULL COMMENT 'the request and the point each batch position measures',
    created_at  DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_studies_owner FOREIGN KEY (owner_id) REFERENCES app_users (id),
    CONSTRAINT fk_studies_batch FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE SET NULL,
    CONSTRAINT ck_studies_kind CHECK (kind IN ('SCALING', 'COMPLEXITY')),
    INDEX ix_studies_owner_created (owner_id, created_at),
    INDEX ix_studies_created (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
