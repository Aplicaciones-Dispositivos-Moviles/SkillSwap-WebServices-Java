package com.innovify.skillswap.moderationdisputes.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The decision of the reviewer.
 *
 * @param outcome          for a certificate review: Upheld (the certificate is legitimate and becomes Verified) or
 *                         Overturned (it is fraudulent and becomes Rejected); for a report: Dismissed (nothing
 *                         changes) or Sanctioned (the reported verifier gets one sanction, reliability minus 25)
 * @param resolutionNotes the observations of the reviewer, required (up to 2000 characters)
 */
public record ResolveDisputeResource(@Schema(allowableValues = {"Upheld", "Overturned", "Dismissed", "Sanctioned"}) String outcome,
                                     String resolutionNotes) {
}
