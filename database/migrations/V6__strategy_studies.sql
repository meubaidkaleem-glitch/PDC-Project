-- Strategy studies (docs/studies.md): every chosen algorithm in every execution mode (sequential, parallel CPU,
-- distributed workers, GPU), compared against its sequential run.
ALTER TABLE studies DROP CHECK ck_studies_kind;
ALTER TABLE studies ADD CONSTRAINT ck_studies_kind CHECK (kind IN ('SCALING', 'COMPLEXITY', 'STRATEGY'));
