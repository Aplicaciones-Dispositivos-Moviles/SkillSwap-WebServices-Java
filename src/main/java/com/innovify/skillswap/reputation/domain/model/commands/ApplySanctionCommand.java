package com.innovify.skillswap.reputation.domain.model.commands;

/**
 * A Verificador senior sanctioned a verifier after the report of a student (R3).
 *
 * @param verifierUserId the sanctioned verifier
 */
public record ApplySanctionCommand(int verifierUserId) {
}
