package com.highway.tolling;

import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.service.EmailService;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Users ask for changes to their own details, and for a new password. */
class ProfileTest extends ApiTest {

    @Autowired private EmailService emails;

    private Object realMailSender;
    private User asha;

    @BeforeEach
    void setUp() {
        realMailSender = ReflectionTestUtils.getField(emails, "mailSender");
        asha = user("Asha");
        User ben = new User("Ben", "ben@example.test", "9000000002");
        users.save(ben);
    }

    @AfterEach
    void turnEmailOff() {
        ReflectionTestUtils.setField(emails, "mailSender", realMailSender);
        ReflectionTestUtils.setField(emails, "emailEnabled", false);
    }

    private ResultActions ask(String field, String value) throws Exception {
        return postJson("/api/profile-requests", """
                {"userId": "%d", "%s": "%s"}
                """.formatted(asha.getUserId(), field, value));
    }

    private ResultActions decide(String decision) throws Exception {
        return mvc.perform(put("/api/profile-requests/{id}/{decision}", profileRequests.findAll().get(0).getId(), decision));
    }

    private User reload() {
        return users.findById(asha.getUserId()).orElseThrow();
    }

    private List<String> told() {
        return notifications.findByUserIdOrderByCreatedAtDesc(asha.getUserId()).stream()
                .map(UserNotification::getMessage).toList();
    }

    @Test
    void onlyWhatWasAskedForIsChanged() throws Exception {
        ask("requestedEmail", " Asha.K@example.test ").andExpect(status().isOk());
        User corrected = reload();
        corrected.setPhoneNumber("9000000077"); // by an admin, while the request waits
        users.save(corrected);

        decide("approve").andExpect(status().isOk());
        assertThat(reload().getEmail()).isEqualTo("asha.k@example.test");
        assertThat(reload().getPhoneNumber()).isEqualTo("9000000077");
        assertThat(told()).containsExactly("Log in with asha.k@example.test from now on.");
    }

    @Test
    void approvingWhatAnAdminHasAlreadyChangedIsExplained() throws Exception {
        ask("requestedPhone", "9000000077").andExpect(status().isOk());
        User corrected = reload();
        corrected.setPhoneNumber("9000000077");
        users.save(corrected);

        decide("approve").andExpect(status().isOk());
        assertThat(told()).containsExactly("Your details are up to date.");
    }

    @ParameterizedTest
    @CsvSource({
            "requestedEmail, not-an-email, Enter a valid email.",
            "requestedEmail, BEN@example.test, already registered",
            "requestedPhone, 12, Enter a valid phone number.",
            "requestedPhone, 9000000002, already registered",
            "requestedName, Asha, Nothing was changed.",
            "requestedName, '  ', Nothing was changed."
    })
    void badChangesAreRefusedAtOnce(String field, String value, String reason) throws Exception {
        ask(field, value).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString(reason)));
        assertThat(profileRequests.count()).isZero();
    }

    @Test
    void numberThatWasTakenInTheMeantimeIsNotApproved() throws Exception {
        ask("requestedPhone", "9000000055").andExpect(status().isOk());
        users.save(new User("Chitra", "chitra@example.test", "9000000055"));
        decide("approve").andExpect(status().isBadRequest());
        assertThat(reload().getPhoneNumber()).isEqualTo("9000000001");
        decide("reject").andExpect(status().isOk());
        assertThat(told()).containsExactly("An admin declined the changes to your profile.");
    }

    @Test
    void passwordLinkIsOnlyPromisedWhenItWasSent() throws Exception {
        String url = "/api/users/" + asha.getUserId() + "/password-link";
        mvc.perform(post(url)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString("Ask an admin")));

        JavaMailSender mail = Mockito.mock(JavaMailSender.class);
        Mockito.when(mail.createMimeMessage()).thenAnswer(call -> new MimeMessage((jakarta.mail.Session) null));
        ReflectionTestUtils.setField(emails, "mailSender", mail);
        ReflectionTestUtils.setField(emails, "emailEnabled", true);
        mvc.perform(post(url)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value("asha@example.test"));
        assertThat(passwordTokens.count()).isEqualTo(1);
        LocalDateTime expires = passwordTokens.findAll().get(0).getExpiresAt();

        Mockito.doThrow(new MailSendException("mail server is down")).when(mail).send(any(MimeMessage.class));
        mvc.perform(post(url)).andExpect(status().isServiceUnavailable());
        // The link that was sent before still works
        assertThat(passwordTokens.findAll()).singleElement().satisfies(token -> assertThat(token.getExpiresAt()).isEqualTo(expires));
    }
}
