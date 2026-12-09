# Document Master and folder deployment

The document master update adds person-specific loan document requirements. Before starting this backend against an existing Oracle schema, confirm that `LOS_LOAN_APPLICATION_FILE.PERSON_REFERENCE` exists. If it is absent, apply `src/main/resources/db/migration/V37__loan_document_person_reference.sql` once using the normal database change process. Existing document rows remain unassigned; the migration does not infer their owner. The checked-in configuration disables Flyway by default, so deploying the application does not automatically apply the migration unless the deployment overrides that setting.

The document folders derive categories from Document Master and the explicit known-type rules; they do not move files or rewrite existing document records. Unlinked or ambiguous files remain uncategorised. The file preview uses the existing authenticated document download endpoints.

The PDF field reader uses PDFBox for selectable text only. It does not perform OCR, verify identity, or save the PDF as a customer document.
