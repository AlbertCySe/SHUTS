package com.highway.tolling.service;

import org.springframework.transaction.annotation.Transactional;
import com.highway.tolling.model.*;
import com.highway.tolling.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class VehicleRequestService {

    private static final String NUMBER = "(?=.*\\d)[A-Z0-9]{4,15}";

    private final VehicleRequestRepository requestRepo;
    private final VehicleRepository vehicleRepo;
    private final UserRepository userRepo;
    private final UserNotificationRepository notificationRepo;

    @Autowired
    public VehicleRequestService(VehicleRequestRepository requestRepo,
                                 VehicleRepository vehicleRepo,
                                 UserRepository userRepo,
                                 UserNotificationRepository notificationRepo) {
        this.requestRepo = requestRepo;
        this.vehicleRepo = vehicleRepo;
        this.userRepo = userRepo;
        this.notificationRepo = notificationRepo;
    }

    /** User submits a vehicle action request */
    public VehicleRequest submit(Map<String, String> body) {
        VehicleRequest req = new VehicleRequest();
        req.setUserId(Long.parseLong(body.get("userId")));
        req.setRequestType(VehicleRequest.RequestType.valueOf(String.valueOf(body.get("requestType"))));
        req.setReason(body.getOrDefault("reason", ""));

        if (body.containsKey("vehicleId") && body.get("vehicleId") != null && !body.get("vehicleId").isBlank()) {
            req.setVehicleId(Long.parseLong(body.get("vehicleId")));
        }
        if (body.containsKey("requestedVehicleNumber")) req.setRequestedVehicleNumber(clean(body.get("requestedVehicleNumber")));
        if (body.containsKey("requestedVehicleType"))   req.setRequestedVehicleType(body.get("requestedVehicleType"));
        if (req.getRequestType() == VehicleRequest.RequestType.SELL) {
            req.setNewOwnerUserId(findBuyer(body.get("newOwnerEmail")));
        }
        checkRequest(req);
        return requestRepo.save(req);
    }

    /** As on the plate, without spaces or dashes: otherwise the same vehicle could be registered twice. */
    private static String clean(String number) {
        return number == null || number.isBlank() ? null : number.replaceAll("[\\s-]", "").toUpperCase();
    }

    private Long findBuyer(String email) {
        return userRepo.findByEmailIgnoreCase(email == null ? "" : email.trim())
                .filter(buyer -> buyer.getRole() == UserRole.USER).map(User::getUserId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No user has this email. The new owner has to register first."));
    }

    /** Checked when submitted and again when approved, because the vehicle may have changed hands since. */
    private void checkRequest(VehicleRequest req) {
        VehicleRequest.RequestType type = req.getRequestType();
        String number = clean(req.getRequestedVehicleNumber());

        if (type == VehicleRequest.RequestType.ADD) {
            if (number == null || req.getRequestedVehicleType() == null || req.getRequestedVehicleType().isBlank()) {
                throw new IllegalArgumentException("Vehicle number and type are required.");
            }
        } else {
            Vehicle vehicle = req.getVehicleId() == null ? null : vehicleRepo.findById(req.getVehicleId()).orElse(null);
            if (vehicle == null || !req.getUserId().equals(vehicle.getOwnerId())) {
                throw new IllegalArgumentException("This vehicle does not belong to the requester.");
            }
            if ("SCRAPPED".equals(vehicle.getStatus())) {
                throw new IllegalArgumentException("This vehicle was scrapped, so it cannot be changed any more.");
            }
        }
        if (number != null && (type == VehicleRequest.RequestType.ADD || type == VehicleRequest.RequestType.MODIFY)) {
            if (!number.matches(NUMBER)) {
                throw new IllegalArgumentException("Enter the number as on the plate, such as TN45 AB 1234.");
            }
            if (vehicleRepo.findByVehicleNumber(number)
                    .filter(other -> !other.getVehicleId().equals(req.getVehicleId())).isPresent()) {
                throw new IllegalArgumentException("That vehicle number is already registered.");
            }
        }
        if (type == VehicleRequest.RequestType.SELL) {
            if (req.getUserId().equals(req.getNewOwnerUserId())) {
                throw new IllegalArgumentException("This is your own email. Enter the one of the new owner.");
            }
            if (req.getNewOwnerUserId() == null || !userRepo.existsById(req.getNewOwnerUserId())) {
                throw new IllegalArgumentException("The new owner has no account any more.");
            }
        }
    }

    private VehicleRequest findPending(Long requestId) {
        VehicleRequest req = requestRepo.findWithLockById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found: " + requestId));
        if (req.getStatus() != VehicleRequest.RequestStatus.PENDING) {
            throw new IllegalArgumentException("This request was already " + req.getStatus().name().toLowerCase() + ".");
        }
        return req;
    }

    public List<VehicleRequest> getAll()               { return requestRepo.findAllByOrderByCreatedAtDesc(); }
    public List<VehicleRequest> getByUser(Long userId) { return requestRepo.findByUserIdOrderByCreatedAtDesc(userId); }
    public long getPendingCount()                      { return requestRepo.countByStatus(VehicleRequest.RequestStatus.PENDING); }

    /** Admin approves — executes the action */
    @Transactional
    public VehicleRequest approve(Long requestId, String adminNotes) {
        VehicleRequest req = findPending(requestId);
        checkRequest(req);

        String title, message;
        if (req.getRequestType() == VehicleRequest.RequestType.ADD) {
            Vehicle added = new Vehicle(clean(req.getRequestedVehicleNumber()), typeOf(req),
                    userRepo.findById(req.getUserId()).orElseThrow(() -> new IllegalArgumentException("User not found.")));
            vehicleRepo.save(added);
            title = "Vehicle added";
            message = added.getVehicleNumber() + " is registered. Its trips on tolled highways are recorded from now on.";
        } else {
            Vehicle vehicle = vehicleRepo.findById(req.getVehicleId()).orElseThrow();
            String number = vehicle.getVehicleNumber();
            switch (req.getRequestType()) {
                case DEACTIVATE -> {
                    vehicle.setStatus("INACTIVE");
                    title = "Vehicle paused";
                    message = number + " is paused. You can ask to use it again at any time.";
                }
                case ACTIVATE -> {
                    vehicle.setStatus("ACTIVE");
                    title = "Vehicle in use again";
                    message = number + " is in use again. Its trips on tolled highways are charged from now on.";
                }
                case SCRAP -> {
                    vehicle.setStatus("SCRAPPED");
                    title = "Vehicle scrapped";
                    message = number + " is marked as scrapped.";
                }
                case SELL -> {
                    User buyer = userRepo.findById(req.getNewOwnerUserId()).orElseThrow();
                    vehicle.setUser(buyer);
                    title = "Vehicle sold";
                    message = number + " belongs to " + buyer.getEmail() + " now.";
                    notificationRepo.save(new UserNotification(buyer.getUserId(), "A vehicle is yours now",
                            number + " was transferred to you. Its trips from now on are on your bill."));
                }
                case MODIFY -> {
                    if (clean(req.getRequestedVehicleNumber()) != null) {
                        vehicle.setVehicleNumber(clean(req.getRequestedVehicleNumber()));
                    }
                    if (req.getRequestedVehicleType() != null && !req.getRequestedVehicleType().isBlank()) {
                        vehicle.setVehicleType(typeOf(req));
                    }
                    title = "Vehicle changed";
                    message = "Your vehicle is now registered as " + vehicle.getVehicleNumber() + ", "
                            + vehicle.getVehicleType().name().toLowerCase() + ".";
                }
                default -> throw new IllegalArgumentException("Unknown request type");
            }
            vehicleRepo.save(vehicle);
        }

        String note = (adminNotes != null && !adminNotes.isBlank()) ? " Admin note: " + adminNotes : "";
        notificationRepo.save(new UserNotification(req.getUserId(), title, message + note));

        req.setStatus(VehicleRequest.RequestStatus.APPROVED);
        req.setAdminNotes(adminNotes);
        req.setReviewedAt(LocalDateTime.now());
        return requestRepo.save(req);
    }

    /** Admin rejects — notifies user */
    @Transactional
    public VehicleRequest reject(Long requestId, String adminNotes) {
        VehicleRequest req = findPending(requestId);

        String reason = (adminNotes != null && !adminNotes.isBlank()) ? " Reason: " + adminNotes : "";
        notificationRepo.save(new UserNotification(req.getUserId(),
                "Request declined", "An admin declined your request to " + wish(req) + "." + reason));

        req.setStatus(VehicleRequest.RequestStatus.REJECTED);
        req.setAdminNotes(adminNotes);
        req.setReviewedAt(LocalDateTime.now());
        return requestRepo.save(req);
    }

    private static VehicleType typeOf(VehicleRequest req) {
        return VehicleType.valueOf(req.getRequestedVehicleType().trim().toUpperCase());
    }

    private String wish(VehicleRequest req) {
        String vehicle = req.getVehicleId() == null ? req.getRequestedVehicleNumber()
                : vehicleRepo.findById(req.getVehicleId()).map(Vehicle::getVehicleNumber).orElse("a vehicle");
        return switch (req.getRequestType()) {
            case ADD -> "add " + vehicle;
            case DEACTIVATE -> "pause " + vehicle;
            case ACTIVATE -> "use " + vehicle + " again";
            case SELL -> "sell " + vehicle;
            case SCRAP -> "scrap " + vehicle;
            case MODIFY -> "change " + vehicle;
        };
    }
}
