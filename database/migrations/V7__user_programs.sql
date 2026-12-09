-- Program Lab (docs/program-lab.md): users' own Java programs, and comparisons of them, which run as studies.
CREATE TABLE user_programs (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    owner_id    BIGINT       NOT NULL,
    name        VARCHAR(200) NOT NULL,
    source      MEDIUMTEXT   NOT NULL,
    kind        VARCHAR(16)  NULL COMMENT 'MAIN or BENCHMARK, known once the program compiled',
    entry_class VARCHAR(300) NULL,
    stdin       MEDIUMTEXT   NULL,
    arguments   TEXT         NULL COMMENT 'one argument list per line (input sets)',
    created_at  DATETIME(3)  NOT NULL,
    updated_at  DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_user_programs_owner FOREIGN KEY (owner_id) REFERENCES app_users (id),
    CONSTRAINT ck_user_programs_kind CHECK (kind IS NULL OR kind IN ('MAIN', 'BENCHMARK')),
    INDEX ix_user_programs_owner (owner_id, updated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE studies DROP CHECK ck_studies_kind;
ALTER TABLE studies ADD CONSTRAINT ck_studies_kind CHECK (kind IN ('SCALING', 'COMPLEXITY', 'STRATEGY', 'PROGRAM'));
