-- Strategy studies, H2 version of ../migrations/V6__strategy_studies.sql.
ALTER TABLE studies DROP CONSTRAINT ck_studies_kind;
ALTER TABLE studies ADD CONSTRAINT ck_studies_kind CHECK (kind IN ('SCALING', 'COMPLEXITY', 'STRATEGY'));
