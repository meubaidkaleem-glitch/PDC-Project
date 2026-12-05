-- Image results (docs/results.md): Core's image algorithms return pictures, which the result store keeps as PNG.
ALTER TABLE experiment_results DROP CHECK ck_results_format;
ALTER TABLE experiment_results
    ADD CONSTRAINT ck_results_format CHECK (storage_format IS NULL OR storage_format IN ('CSV', 'JSON', 'PNG'));
