package com.innovify.skillswap.moderationdisputes.domain.model;

/** Errors of the Moderation &amp; Disputes context. The API code is the PascalCase name (DisputeNotFound...). */
public enum ModerationDisputesError {
    NONE,
    INVALID_OUTCOME,
    INVALID_DISPUTE_STATUS,
    RESOLUTION_NOTES_REQUIRED,
    RESOLUTION_NOTES_TOO_LONG,
    DISPUTE_NOT_FOUND,
    NOT_A_VERIFIER,
    NOT_ASSIGNED_REVIEWER,
    DISPUTE_ALREADY_RESOLVED,
    CERTIFICATE_NOT_SUSPICIOUS,
    REPORT_REASON_REQUIRED,
    REPORT_REASON_TOO_LONG,
    CASE_NOT_FOUND,
    NOT_CASE_OWNER,
    CASE_NOT_RESOLVED,
    CASE_ALREADY_REPORTED,
    OWN_DECISION_NOT_REPORTABLE,
    OPERATION_CANCELLED,
    DATABASE_ERROR,
    INTERNAL_SERVER_ERROR
}
