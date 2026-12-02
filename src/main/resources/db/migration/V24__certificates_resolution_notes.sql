-- Credential Verification: the observations of the Verificador senior who rejected a suspicious certificate when
-- resolving its dispute (US35, Overturned), so the student can read why it was rejected. The same text, up to 500
-- characters, is the reason of the push notification (US16). Null for any other certificate.
ALTER TABLE certificates
    ADD COLUMN resolution_notes character varying(500);

-- The certificates already rejected through a dispute take the notes of the reviewer that resolved it.
UPDATE certificates c
SET resolution_notes = LEFT(BTRIM(d.resolution_notes), 500)
FROM disputes d
WHERE d.source_type = 'CertificateReview'
  AND d.outcome = 'Overturned'
  AND d.source_reference_id = c.id
  AND c.status = 'Rejected'
  AND d.resolution_notes IS NOT NULL
  AND BTRIM(d.resolution_notes) <> '';
