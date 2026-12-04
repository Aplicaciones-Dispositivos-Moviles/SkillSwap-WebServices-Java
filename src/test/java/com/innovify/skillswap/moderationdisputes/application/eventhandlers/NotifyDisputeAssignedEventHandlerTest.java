package com.innovify.skillswap.moderationdisputes.application.eventhandlers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.innovify.skillswap.iam.application.acl.PushNotificationOutcome;
import com.innovify.skillswap.iam.application.acl.UserNotificationsContextFacade;
import com.innovify.skillswap.moderationdisputes.domain.model.events.DisputeAssigned;
import com.innovify.skillswap.moderationdisputes.domain.model.valueobjects.DisputeSourceType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

class NotifyDisputeAssignedEventHandlerTest {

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
    void anAssignedCertificateReview_notifiesTheReviewerWithTheDisputeId() {
        new NotifyDisputeAssignedEventHandler(facade, messages)
                .handle(new DisputeAssigned(12, 4, DisputeSourceType.CERTIFICATE_REVIEW));

        assertThat(sent).singleElement().satisfies(push -> {
            assertThat(push.userId()).isEqualTo(4);
            assertThat(push.title()).isEqualTo("Tienes un certificado por revisar");
            assertThat(push.body()).isEqualTo(
                    "Un certificado fue marcado como sospechoso. Revisa la evidencia y decide si es auténtico.");
            assertThat(push.data()).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "type", "CERTIFICATE_REVIEW_ASSIGNED", "id", "12"));
        });
    }

    @Test
    void anyOtherAssignedDispute_notifiesTheReviewerAsADispute() {
        new NotifyDisputeAssignedEventHandler(facade, messages)
                .handle(new DisputeAssigned(13, 5, DisputeSourceType.USER_REPORT));

        assertThat(sent).singleElement().satisfies(push -> {
            assertThat(push.userId()).isEqualTo(5);
            assertThat(push.title()).isEqualTo("Tienes una disputa por resolver");
            assertThat(push.body()).isEqualTo("Se te asignó una disputa. Revisa la evidencia y resuélvela en la app.");
            assertThat(push.data()).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "type", "DISPUTE_ASSIGNED", "id", "13"));
        });
    }

    @Test
    void whenTheReviewerHasNoDeviceTokenOrThePushFails_theHandlerDoesNotFail() {
        outcome = PushNotificationOutcome.NO_DEVICE_TOKEN;
        var event = new DisputeAssigned(12, 4, DisputeSourceType.CERTIFICATE_REVIEW);

        assertThatCode(() -> new NotifyDisputeAssignedEventHandler(facade, messages).handle(event))
                .doesNotThrowAnyException();
        assertThat(sent).hasSize(1);

        UserNotificationsContextFacade failing = (userId, title, body, data) -> {
            throw new IllegalStateException("FCM is down");
        };
        assertThatCode(() -> new NotifyDisputeAssignedEventHandler(failing, messages).handle(event))
                .doesNotThrowAnyException();
    }
}
