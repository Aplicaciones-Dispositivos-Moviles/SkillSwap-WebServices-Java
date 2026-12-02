package com.innovify.skillswap.moderationdisputes.interfaces.rest.resources;

import java.util.List;

/**
 * A dispute with the evidence to decide it.
 *
 * @param dispute     the dispute
 * @param certificate the certificate under review; null when it no longer exists
 * @param matches     the certificates of other accounts with the same file, number or code, oldest first (at most
 *                    5); empty when none matches or the dispute is not about a certificate
 */
public record DisputeEvidenceResource(DisputeResource dispute, CertificateEvidenceResource certificate,
                                      List<CertificateMatchResource> matches) {
}
