package com.innovify.skillswap.assessmentpeerreview.application.eventhandlers;

import com.innovify.skillswap.assessmentpeerreview.domain.model.events.VerificationCaseAssigned;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.CaseType;
import com.innovify.skillswap.assessmentpeerreview.domain.services.EscalationCalendar;
import com.innovify.skillswap.iam.application.acl.UserNotificationsContextFacade;
import com.innovify.skillswap.shared.domain.events.DomainEventHandler;
import java.time.format.DateTimeFormatter;
import org.springframework.context.MessageSource;

/**
 * The verifier is told that a verification case is theirs to review, on its first assignment and on every
 * reassignment (an appeal, a reevaluation, a suspended or late verifier). The app opens the case by its id.
 */
public class NotifyVerificationCaseAssignedEventHandler implements DomainEventHandler<VerificationCaseAssigned> {

    public static final String NOTIFICATION_TYPE = "VERIFICATION_CASE_ASSIGNED";

    /** The deadline as the verifier reads it, in the time of Lima, e.g. "5 de diciembre a las 15:30". */
    private static final DateTimeFormatter DEADLINE = DateTimeFormatter
            .ofPattern("d 'de' MMMM 'a las' HH:mm", VerifierPushNotifier.NOTIFICATION_LOCALE)
            .withZone(EscalationCalendar.ZONE);

    private final VerifierPushNotifier notifier;

    public NotifyVerificationCaseAssignedEventHandler(UserNotificationsContextFacade notifications,
                                                      MessageSource messageSource) {
        this.notifier = new VerifierPushNotifier(notifications, messageSource);
    }

    @Override
    public void handle(VerificationCaseAssigned event) {
        String caseType = notifier.message(switch (event.caseType()) {
            case QUIZ -> "CaseResolvedPushTypeQuiz";
            case MINI_PROJECT -> "CaseResolvedPushTypeMiniProject";
            case CERTIFICATE -> "CaseResolvedPushTypeCertificate";
        });
        String skill = StudentPushNotifier.skillName(event.skillTag());
        if (event.reviewDueAt() == null) {
            notifier.send(event.verifierUserId(), NOTIFICATION_TYPE, event.caseId(),
                    "VerificationCaseAssignedPushTitle", "VerificationCaseAssignedPushBodyNoDeadline",
                    skill, caseType);
        } else {
            notifier.send(event.verifierUserId(), NOTIFICATION_TYPE, event.caseId(),
                    "VerificationCaseAssignedPushTitle", "VerificationCaseAssignedPushBody",
                    skill, caseType, DEADLINE.format(event.reviewDueAt()));
        }
    }
}
