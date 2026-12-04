-- R3 and R4: a student reports the decision of a verifier, and a medium-risk certificate is reviewed as a case.
-- Every change is additive: no row is changed or removed, and the looser constraints accept every existing row.

-- Moderation & Disputes (R3): the report of a student against the verifier who resolved their case (UserReport). The
-- reason of a report can be up to 1000 characters, and the dispute keeps the decision and the notes reported as they
-- were, since an appeal of the case may change them later.
ALTER TABLE disputes
    ALTER COLUMN reason TYPE character varying(1000);

ALTER TABLE disputes
    ADD COLUMN reported_decision character varying(20),
    ADD COLUMN reported_notes character varying(2000);

ALTER TABLE disputes
    ADD CONSTRAINT ck_disputes_reported_decision
        CHECK (reported_decision IS NULL OR reported_decision IN ('Approved', 'Rejected'));

-- Assessment & Peer Review: when the student reported the decision on their case, so the app knows it was reported.
-- Null for every existing case, which was never reported.
ALTER TABLE verification_cases
    ADD COLUMN reported_at timestamp with time zone;

-- A case is reported once, however many requests arrive at the same time.
CREATE UNIQUE INDEX ux_disputes_user_report ON disputes (source_reference_id)
    WHERE source_type = 'UserReport';

-- Assessment & Peer Review (R4): a medium-risk certificate linked to a node opens a case of type Certificate, whose
-- origin is the certificate (a logical reference to certificates, as the other origins). Exactly one origin is set.
ALTER TABLE verification_cases
    ADD COLUMN certificate_id integer;

ALTER TABLE verification_cases
    DROP CONSTRAINT ck_verification_cases_origin;
ALTER TABLE verification_cases
    ADD CONSTRAINT ck_verification_cases_origin CHECK (num_nonnulls(attempt_id, submission_id, certificate_id) = 1);

ALTER TABLE verification_cases
    DROP CONSTRAINT ck_verification_cases_case_type;
ALTER TABLE verification_cases
    ADD CONSTRAINT ck_verification_cases_case_type CHECK (case_type IN ('Quiz', 'MiniProject', 'Certificate'));

-- One case per certificate.
CREATE UNIQUE INDEX ux_verification_cases_certificate
    ON verification_cases (certificate_id) WHERE certificate_id IS NOT NULL;
