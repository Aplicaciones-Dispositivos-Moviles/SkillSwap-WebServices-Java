package com.innovify.skillswap.moderationdisputes.application.eventhandlers;

import com.innovify.skillswap.iam.application.acl.UserNotificationsContextFacade;
import com.innovify.skillswap.moderationdisputes.domain.model.events.DisputeAssigned;
import com.innovify.skillswap.moderationdisputes.domain.model.valueobjects.DisputeSourceType;
import com.innovify.skillswap.shared.domain.events.DomainEventHandler;
import org.springframework.context.MessageSource;

/**
 * The reviewer (a Verificador senior, or the fallback verifier) is told that a dispute is theirs to resolve. A
 * suspicious certificate is announced as a certificate review; any other dispute as a dispute. In both cases the app
 * opens the dispute by its id.
 */
public class NotifyDisputeAssignedEventHandler implements DomainEventHandler<DisputeAssigned> {

    public static final String DISPUTE_TYPE = "DISPUTE_ASSIGNED";
    public static final String CERTIFICATE_REVIEW_TYPE = "CERTIFICATE_REVIEW_ASSIGNED";

    private final VerifierPushNotifier notifier;

    public NotifyDisputeAssignedEventHandler(UserNotificationsContextFacade notifications,
                                             MessageSource messageSource) {
        this.notifier = new VerifierPushNotifier(notifications, messageSource);
    }

    @Override
    public void handle(DisputeAssigned event) {
        if (event.sourceType() == DisputeSourceType.CERTIFICATE_REVIEW) {
            notifier.send(event.reviewerUserId(), CERTIFICATE_REVIEW_TYPE, event.disputeId(),
                    "CertificateReviewAssignedPushTitle", "CertificateReviewAssignedPushBody");
        } else {
            notifier.send(event.reviewerUserId(), DISPUTE_TYPE, event.disputeId(),
                    "DisputeAssignedPushTitle", "DisputeAssignedPushBody");
        }
    }
}
