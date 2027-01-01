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
import java.util.List;
import java.util.Objects;

@Service
public class ProfileUpdateRequestService {

    private final ProfileUpdateRequestRepository requestRepo;
    private final UserRepository userRepo;
    private final UserNotificationRepository notificationRepo;
    private final UserService userService;
    private final Validator validator;

    @Autowired
    public ProfileUpdateRequestService(ProfileUpdateRequestRepository requestRepo,
                                       UserRepository userRepo,
                                       UserNotificationRepository notificationRepo,
                                       UserService userService,
                                       Validator validator) {
        this.requestRepo = requestRepo;
        this.userRepo = userRepo;
        this.notificationRepo = notificationRepo;
        this.userService = userService;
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
        userService.checkNotTaken(user, req.getRequestedEmail(), req.getRequestedPhone());
        return requestRepo.save(req);
    }

    /** The new value, checked by the same rules as when a user is added, or the current one if nothing was entered */
    private String wanted(String field, String value, String current) {
        if (value == null || value.isBlank() || value.trim().equals(current)) {
            return current;
        }
        validator.validateValue(UserForms.Details.class, field, value.trim()).stream().findFirst().ifPresent(problem -> {
            throw new IllegalArgumentException(problem.getMessage());
        });
        return value.trim();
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

    /** User: get profile update requests by user ID */
    public List<ProfileUpdateRequest> getRequestsByUser(Long userId) {
        return requestRepo.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /** Admin: approve request, apply changes to user, and notify user */
    @Transactional
    public ProfileUpdateRequest approveRequest(Long requestId, String adminNotes) {
        ProfileUpdateRequest req = findPending(requestId);

        User user = userRepo.findById(req.getUserId())
                .orElseThrow(() -> new IllegalArgumentException("This user has no account any more."));

        // Only what was asked for: an admin may have corrected the rest since
        List<String> changes = userService.changeDetails(user,
                newName(req) ? req.getRequestedName() : user.getName(),
                newEmail(req) ? req.getRequestedEmail() : user.getEmail(),
                newPhone(req) ? req.getRequestedPhone() : user.getPhoneNumber());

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
                (changes.isEmpty() ? "Your details are up to date." : String.join(" ", changes)) + noteText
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
