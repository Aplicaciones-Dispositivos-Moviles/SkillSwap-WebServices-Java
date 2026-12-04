-- Business rules R1, R2 and R5 (R1 needs no schema change).
--
-- R5: the final demonstration is no longer scheduled for a future moment. The student starts it and has a time limit
-- to upload the video: 3 days for an AdvancedProject, 24 hours for a SupervisedExam. When the deadline passes without
-- a video it becomes 'Expired' and the student can start another one.
--
-- The change is additive: scheduled_at is kept (nullable, no longer written) so no data is lost. The rows created
-- before this version (a few test rows) are migrated as follows:
--   started_at   = created_at (when the student scheduled it)
--   due_at       = scheduled_at (or created_at, if later) plus the time limit of the modality, so the student keeps
--                  at least the moment they had chosen; a 'Scheduled' row whose deadline already passed is expired by the scheduler (or shown
--                  as expired when it is read) and the student can start again.
--   instructions = the fixed statement of the modality, in Spanish (the language of the users so far), with the skill
--                  of the demonstration.
ALTER TABLE final_demonstrations
    ADD COLUMN started_at timestamp with time zone,
    ADD COLUMN due_at timestamp with time zone,
    ADD COLUMN instructions character varying(2000);

UPDATE final_demonstrations
SET started_at = created_at,
    due_at = greatest(scheduled_at, created_at)
        + CASE modality WHEN 'AdvancedProject' THEN interval '3 days' ELSE interval '24 hours' END,
    instructions = CASE modality
        WHEN 'AdvancedProject' THEN
            'Construye un proyecto que aplique las habilidades de la ruta: ' || replace(skill_tag, '-', ' ')
            || '. Graba un video de hasta 25 MB, con la cámara y el micrófono encendidos, en el que lo muestres '
            || 'funcionando y expliques cómo lo construiste, y súbelo dentro de los próximos 3 días. Tu Verificador '
            || 'lo calificará de 0 a 100 con la rúbrica; con 70 o más se aprueba.'
        ELSE
            'Resuelve por tu cuenta un ejercicio práctico de cada habilidad de la ruta: ' || replace(skill_tag, '-', ' ')
            || '. Graba toda la sesión en un solo video de hasta 25 MB, con la cámara y el micrófono encendidos, '
            || 'explicando tu razonamiento, y súbelo dentro de las próximas 24 horas. Tu Verificador lo calificará de '
            || '0 a 100 con la rúbrica; con 70 o más se aprueba.'
        END
WHERE started_at IS NULL;

ALTER TABLE final_demonstrations
    ALTER COLUMN started_at SET NOT NULL,
    ALTER COLUMN due_at SET NOT NULL,
    ALTER COLUMN instructions SET NOT NULL,
    ALTER COLUMN scheduled_at DROP NOT NULL,
    ADD CONSTRAINT ck_final_demonstrations_deadline CHECK (due_at > started_at);

ALTER TABLE final_demonstrations DROP CONSTRAINT ck_final_demonstrations_status;
ALTER TABLE final_demonstrations
    ADD CONSTRAINT ck_final_demonstrations_status CHECK (
        status IN ('Scheduled', 'VideoSubmitted', 'Approved', 'Rejected', 'Cancelled', 'Expired'));

-- The verifier lists its demonstrations by deadline; the scheduler looks for the overdue ones still waiting a video.
CREATE INDEX ix_final_demonstrations_verifier_due ON final_demonstrations (verifier_user_id, due_at);
CREATE INDEX ix_final_demonstrations_overdue ON final_demonstrations (due_at) WHERE status = 'Scheduled';

-- R2: the founding verifiers, enabled by hand by the team at launch, are Verificadores senior with a reliability of
-- 90 or more even without the Gold rank. Seniority stays computed; only the flag is stored. It is set once, directly
-- in the database (docs/founding-verifiers.md); there is no endpoint nor migration that marks anyone.
ALTER TABLE verifier_profiles
    ADD COLUMN founder boolean NOT NULL DEFAULT false;
