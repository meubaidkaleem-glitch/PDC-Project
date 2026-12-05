-- Image results, H2 version of ../migrations/V4__image_results.sql.
ALTER TABLE experiment_results DROP CONSTRAINT ck_results_format;
ALTER TABLE experiment_results
    ADD CONSTRAINT ck_results_format CHECK (storage_format IS NULL OR storage_format IN ('CSV', 'JSON', 'PNG'));
