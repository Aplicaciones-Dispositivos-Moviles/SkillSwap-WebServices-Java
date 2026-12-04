package com.innovify.skillswap.assessmentpeerreview.application.eventhandlers;

import com.innovify.skillswap.iam.application.acl.PushNotificationOutcome;
import com.innovify.skillswap.iam.application.acl.UserNotificationsContextFacade;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;

/**
 * Sends the push notifications of Assessment &amp; Peer Review to a verifier (Firebase Cloud Messaging, through
 * Identity &amp; Access), in Latin American Spanish like the ones of the students. The data is always the pair the
 * verifier app reads: {@code type}, the kind of work, and {@code id}, what the app opens. When the verifier did
 * not grant the notification permission (no device token) nothing is sent, and a failed push never reaches the
 * caller: the assignment is already stored and the work is listed in the app anyway.
 */
final class VerifierPushNotifier {

    private static final Logger log = LoggerFactory.getLogger(VerifierPushNotifier.class);

    static final Locale NOTIFICATION_LOCALE = Locale.forLanguageTag("es-419");

    private final UserNotificationsContextFacade notifications;
    private final MessageSource messageSource;

    VerifierPushNotifier(UserNotificationsContextFacade notifications, MessageSource messageSource) {
        this.notifications = notifications;
        this.messageSource = messageSource;
    }

    /**
     * @param type          the kind of work, so the app opens the right screen
     * @param id            the id of what the app opens
     * @param bodyArguments the arguments of the body message
     */
    void send(int verifierUserId, String type, int id, String titleCode, String bodyCode, Object... bodyArguments) {
        try {
            PushNotificationOutcome outcome = notifications.sendPushNotification(verifierUserId, message(titleCode),
                    message(bodyCode, bodyArguments), Map.of("type", type, "id", String.valueOf(id)));
            log.info("Push notification {} {} to the verifier {}: {}", type, id, verifierUserId, outcome);
        } catch (RuntimeException exception) {
            log.warn("Push notification {} {} to the verifier {} failed", type, id, verifierUserId, exception);
        }
    }

    String message(String code, Object... arguments) {
        return messageSource.getMessage(code, arguments, code, NOTIFICATION_LOCALE);
    }
}
