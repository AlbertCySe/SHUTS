package com.highway.tolling.security;

import com.highway.tolling.model.UserRole;
import com.highway.tolling.repository.BillRepository;
import com.highway.tolling.repository.UserNotificationRepository;
import com.highway.tolling.repository.VehicleRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Ownership checks for @PreAuthorize, for example @PreAuthorize("@access.isSelf(#userId)").
 * Admins pass every check. Something that does not exist belongs to nobody.
 */
@Component("access")
public class AccessRules {

    private final VehicleRepository vehicles;
    private final BillRepository bills;
    private final UserNotificationRepository notifications;

    public AccessRules(VehicleRepository vehicles, BillRepository bills, UserNotificationRepository notifications) {
        this.vehicles = vehicles;
        this.bills = bills;
        this.notifications = notifications;
    }

    public boolean isSelf(Long userId) {
        return isAdmin() || (userId != null && userId.equals(currentUserId()));
    }

    /** For ids that arrive as text in a request body. */
    public boolean isSelfText(String userId) {
        Long current = currentUserId();
        return isAdmin() || (current != null && current.toString().equals(userId));
    }

    public boolean ownsVehicle(Long vehicleId) {
        return isAdmin() || currentUserId() != null && vehicles.existsByVehicleIdAndUser_UserId(vehicleId, currentUserId());
    }

    public boolean ownsBill(Long billId) {
        return isAdmin() || currentUserId() != null && bills.existsByBillIdAndUserId(billId, currentUserId());
    }

    public boolean ownsNotification(Long id) {
        return isAdmin() || currentUserId() != null && notifications.existsByIdAndUserId(id, currentUserId());
    }

    private static boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + UserRole.ADMIN));
    }

    private static Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AuthenticatedUser user ? user.userId() : null;
    }
}
