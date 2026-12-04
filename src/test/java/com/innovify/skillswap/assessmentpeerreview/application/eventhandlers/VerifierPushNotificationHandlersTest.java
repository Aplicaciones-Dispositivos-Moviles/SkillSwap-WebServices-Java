package com.innovify.skillswap.assessmentpeerreview.application.eventhandlers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.innovify.skillswap.assessmentpeerreview.domain.model.events.VerificationCaseAssigned;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.CaseType;
import com.innovify.skillswap.iam.application.acl.PushNotificationOutcome;
import com.innovify.skillswap.iam.application.acl.UserNotificationsContextFacade;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

class VerifierPushNotificationHandlersTest {

    private record Sent(int userId, String title, String body, Map<String, String> data) {
    }

    private final List<Sent> sent = new ArrayList<>();
    private PushNotificationOutcome outcome = PushNotificationOutcome.SENT;
    private final UserNotificationsContextFacade facade = (userId, title, body, data) -> {
        sent.add(new Sent(userId, title, body, data));
        return outcome;
    };
    private final ResourceBundleMessageSource messages = messages();

    private static ResourceBundleMessageSource messages() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    @Test
    void anAssignedCase_notifiesItsVerifierWithTheTypeAndTheCaseId() {
        // 20:30 UTC is 15:30 in Lima.
        new NotifyVerificationCaseAssignedEventHandler(facade, messages).handle(new VerificationCaseAssigned(33, 9,
                "sql-fundamentals", CaseType.QUIZ, Instant.parse("2026-12-05T20:30:00Z")));

        assertThat(sent).singleElement().satisfies(push -> {
            assertThat(push.userId()).isEqualTo(9);
            assertThat(push.title()).isEqualTo("Tienes un caso nuevo por revisar");
            assertThat(push.body()).isEqualTo(
                    "Revisa el quiz de sql fundamentals antes del 5 de diciembre a las 15:30.");
            assertThat(push.data()).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "type", "VERIFICATION_CASE_ASSIGNED", "id", "33"));
        });
    }

    @Test
    void anAssignedCaseWithoutDeadline_stillNotifiesItsVerifier() {
        new NotifyVerificationCaseAssignedEventHandler(facade, messages).handle(new VerificationCaseAssigned(34, 9,
                "oop", CaseType.MINI_PROJECT, null));

        assertThat(sent).singleElement().satisfies(push -> {
            assertThat(push.title()).isNotBlank();
            assertThat(push.body()).isEqualTo("Revisa el miniproyecto de oop en la app.");
            assertThat(push.data()).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "type", "VERIFICATION_CASE_ASSIGNED", "id", "34"));
        });
    }

    @Test
    void whenTheVerifierHasNoDeviceTokenOrThePushFails_theHandlerDoesNotFail() {
        outcome = PushNotificationOutcome.NO_DEVICE_TOKEN;
        var event = new VerificationCaseAssigned(33, 9, "oop", CaseType.QUIZ, null);

        assertThatCode(() -> new NotifyVerificationCaseAssignedEventHandler(facade, messages).handle(event))
                .doesNotThrowAnyException();
        assertThat(sent).hasSize(1);

        UserNotificationsContextFacade failing = (userId, title, body, data) -> {
            throw new IllegalStateException("FCM is down");
        };
        assertThatCode(() -> new NotifyVerificationCaseAssignedEventHandler(failing, messages).handle(event))
                .doesNotThrowAnyException();
    }
}
