package com.highway.tolling.service;

import com.highway.tolling.dto.UserForms;
import jakarta.validation.Validator;
import org.springframework.transaction.annotation.Transactional;
import com.highway.tolling.model.ProfileUpdateRequest;
import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.repository.ProfileUpdateRequestRepository;
import com.highway.tolling.repository.UserNotificationRepository;
import com.highway.tolling.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class ProfileUpdateRequestService {

    private final ProfileUpdateRequestRepository requestRepo;
    private final UserRepository userRepo;
    private final UserNotificationRepository notificationRepo;
    private final Validator validator;

    @Autowired
    public ProfileUpdateRequestService(ProfileUpdateRequestRepository requestRepo,
                                       UserRepository userRepo,
                                       UserNotificationRepository notificationRepo,
                                       Validator validator) {
        this.requestRepo = requestRepo;
        this.userRepo = userRepo;
        this.notificationRepo = notificationRepo;
        this.validator = validator;
    }

    /** User submits a new profile update request. What is left empty stays as it is. */
    public ProfileUpdateRequest submitRequest(Long userId, String reqName, String reqEmail, String reqPhone) {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        ProfileUpdateRequest req = new ProfileUpdateRequest();
        req.setUserId(userId);
        req.setCurrentName(user.getName());
        req.setCurrentEmail(user.getEmail());
        req.setCurrentPhone(user.getPhoneNumber());
        req.setRequestedName(wanted("name", reqName, user.getName()));
        req.setRequestedEmail(wanted("email", reqEmail == null ? null : reqEmail.toLowerCase(), user.getEmail()));
        req.setRequestedPhone(wanted("phoneNumber", reqPhone, user.getPhoneNumber()));

        if (!newName(req) && !newEmail(req) && !newPhone(req)) {
            throw new IllegalArgumentException("Nothing was changed.");
        }
        checkNotTaken(req, user);
        return requestRepo.save(req);
    }

    /** The new value, checked by the same rules as when a user is added, or the current one if nothing was entered */
    private String wanted(String field, String value, String current) {
        if (value == null || value.isBlank() || value.trim().equals(current)) {
            return current;
        }
        validator.validateValue(UserForms.Create.class, field, value.trim()).stream().findFirst().ifPresent(problem -> {
            throw new IllegalArgumentException(problem.getMessage());
        });
        return value.trim();
    }

    /** Checked when submitted and again when approved, because someone may have registered since. */
    private void checkNotTaken(ProfileUpdateRequest req, User user) {
        if (newEmail(req) && userRepo.findByEmailIgnoreCase(req.getRequestedEmail())
                .filter(other -> !other.getUserId().equals(user.getUserId())).isPresent()) {
            throw new IllegalArgumentException("That email is already registered to someone else.");
        }
        if (newPhone(req) && !req.getRequestedPhone().equals(user.getPhoneNumber())
                && userRepo.existsByPhoneNumber(req.getRequestedPhone())) {
            throw new IllegalArgumentException("That phone number is already registered to someone else.");
        }
    }

    private static boolean newName(ProfileUpdateRequest req) {
        return !Objects.equals(req.getRequestedName(), req.getCurrentName());
    }

    private static boolean newEmail(ProfileUpdateRequest req) {
        return !Objects.equals(req.getRequestedEmail(), req.getCurrentEmail());
    }

    private static boolean newPhone(ProfileUpdateRequest req) {
        return !Objects.equals(req.getRequestedPhone(), req.getCurrentPhone());
    }

    /** Admin: get all requests */
    public List<ProfileUpdateRequest> getAllRequests() {
        return requestRepo.findAllByOrderByCreatedAtDesc();
    }

    /** User: get profile update requests by user ID */
    public List<ProfileUpdateRequest> getRequestsByUser(Long userId) {
        return requestRepo.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /** Admin: get pending count for badge */
    public long getPendingCount() {
        return requestRepo.countByStatus(ProfileUpdateRequest.RequestStatus.PENDING);
    }

    /** Admin: approve request, apply changes to user, and notify user */
    @Transactional
    public ProfileUpdateRequest approveRequest(Long requestId, String adminNotes) {
        ProfileUpdateRequest req = findPending(requestId);

        User user = userRepo.findById(req.getUserId())
                .orElseThrow(() -> new RuntimeException("User not found: " + req.getUserId()));

        checkNotTaken(req, user);

        // Only what was asked for: an admin may have corrected the rest since
        List<String> changes = new ArrayList<>();
        if (newName(req)) {
            user.setName(req.getRequestedName());
            changes.add("Your name is now " + req.getRequestedName() + ".");
        }
        if (newEmail(req)) {
            user.setEmail(req.getRequestedEmail());
            changes.add("Log in with " + req.getRequestedEmail() + " from now on.");
        }
        if (newPhone(req)) {
            user.setPhoneNumber(req.getRequestedPhone());
            changes.add("Your phone number is now " + req.getRequestedPhone() + ".");
        }
        userRepo.save(user);

        req.setStatus(ProfileUpdateRequest.RequestStatus.APPROVED);
        req.setAdminNotes(adminNotes);
        req.setReviewedAt(LocalDateTime.now());
        requestRepo.save(req);

        // Notify the user
        String noteText = (adminNotes != null && !adminNotes.isBlank())
                ? " Admin note: " + adminNotes
                : "";
        notificationRepo.save(new UserNotification(
                req.getUserId(),
                "Profile changed",
                String.join(" ", changes) + noteText
        ));

        return req;
    }

    /** Admin: reject request and notify user */
    @Transactional
    public ProfileUpdateRequest rejectRequest(Long requestId, String adminNotes) {
        ProfileUpdateRequest req = findPending(requestId);

        req.setStatus(ProfileUpdateRequest.RequestStatus.REJECTED);
        req.setAdminNotes(adminNotes);
        req.setReviewedAt(LocalDateTime.now());
        requestRepo.save(req);

        // Notify the user
        String noteText = (adminNotes != null && !adminNotes.isBlank())
                ? " Reason: " + adminNotes
                : "";
        notificationRepo.save(new UserNotification(
                req.getUserId(),
                "Profile change declined",
                "An admin declined the changes to your profile." + noteText
        ));

        return req;
    }

    private ProfileUpdateRequest findPending(Long requestId) {
        ProfileUpdateRequest req = requestRepo.findWithLockById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found: " + requestId));
        if (req.getStatus() != ProfileUpdateRequest.RequestStatus.PENDING) {
            throw new IllegalArgumentException("This request was already " + req.getStatus().name().toLowerCase() + ".");
        }
        return req;
    }
}
