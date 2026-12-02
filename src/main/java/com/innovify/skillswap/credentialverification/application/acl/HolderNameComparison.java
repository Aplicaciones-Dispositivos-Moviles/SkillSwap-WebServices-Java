package com.innovify.skillswap.credentialverification.application.acl;

/**
 * How the holder read from a certificate compares with the registered name of its owner, so the reviewer can tell a
 * name that matched from one that could not be compared.
 */
public enum HolderNameComparison {

    /** The holder is the registered name of the owner. */
    MATCH("Match"),
    /** The holder is somebody else: the certificate was flagged as suspicious for it, or the names differ now. */
    MISMATCH("Mismatch"),
    /** The OCR did not read a holder, or the account has no registered name. */
    NOT_COMPARABLE("NotComparable");

    private final String value;

    HolderNameComparison(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
