package com.highway.tolling.service;

import com.highway.tolling.dto.AdminRequest;
import com.highway.tolling.dto.AdminRequest.Kind;
import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.DataAnomaly;
import com.highway.tolling.model.ProfileUpdateRequest;
import com.highway.tolling.model.RechargeStatus;
import com.highway.tolling.model.User;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleRequest;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.model.WalletRechargeRequest;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.ProfileUpdateRequestRepository;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.repository.VehicleRequestRepository;
import com.highway.tolling.repository.WalletRechargeRequestRepository;
import com.highway.tolling.repository.WalletRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Everything that waits for an admin, as one list. Each kind is decided through its own endpoints. */
@Service
public class AdminRequestService {

    private final WalletRechargeRequestRepository recharges;
    private final VehicleRequestRepository vehicleRequests;
    private final ProfileUpdateRequestRepository profileRequests;
    private final AlertService alertService;
    private final BillService billService;
    private final UserRepository users;
    private final VehicleRepository vehicles;
    private final WalletRepository wallets;
    private final HighwayUsageRepository usage;

    public AdminRequestService(WalletRechargeRequestRepository recharges, VehicleRequestRepository vehicleRequests,
            ProfileUpdateRequestRepository profileRequests, AlertService alertService, BillService billService,
            UserRepository users, VehicleRepository vehicles, WalletRepository wallets, HighwayUsageRepository usage) {
        this.recharges = recharges;
        this.vehicleRequests = vehicleRequests;
        this.profileRequests = profileRequests;
        this.alertService = alertService;
        this.billService = billService;
        this.users = users;
        this.vehicles = vehicles;
        this.wallets = wallets;
        this.usage = usage;
    }

    /** Recharges first, then vehicles, profiles, alerts and failed payments; within each the newest first. */
    @Transactional(readOnly = true)
    public List<AdminRequest> getWaiting() {
        List<WalletRechargeRequest> money = recharges.findByStatusOrderByRequestDateDesc(RechargeStatus.PENDING);
        List<VehicleRequest> changes = vehicleRequests.findByStatusOrderByCreatedAtDesc(VehicleRequest.RequestStatus.PENDING);
        List<ProfileUpdateRequest> profiles =
                profileRequests.findByStatusOrderByCreatedAtDesc(ProfileUpdateRequest.RequestStatus.PENDING);
        List<DataAnomaly> alerts = alertService.getOpen();
        List<Bill> unpaid = billService.failedPayments();

        // Loaded together, not one by one
        Map<Long, Vehicle> vehicleById = byId(vehicles.findAllById(ids(Stream.concat(
                changes.stream().map(VehicleRequest::getVehicleId), alerts.stream().map(DataAnomaly::getVehicleId)))),
                Vehicle::getVehicleId);
        Map<Long, User> userById = byId(users.findAllById(ids(Stream.of(
                changes.stream().map(VehicleRequest::getUserId), changes.stream().map(VehicleRequest::getNewOwnerUserId),
                profiles.stream().map(ProfileUpdateRequest::getUserId), unpaid.stream().map(Bill::getUserId))
                .flatMap(Function.identity()))), User::getUserId);
        Map<Long, BigDecimal> balances = wallets.findByUser_UserIdIn(ids(Stream.concat(
                money.stream().map(request -> request.getUser().getUserId()), unpaid.stream().map(Bill::getUserId))))
                .stream().collect(Collectors.toMap(wallet -> wallet.getUser().getUserId(), Wallet::getBalance));

        List<AdminRequest> waiting = new ArrayList<>();
        for (WalletRechargeRequest request : money) {
            User user = request.getUser();
            waiting.add(new AdminRequest(Kind.RECHARGE, request.getRequestId(), request.getRequestDate(), user.getName(),
                    new AdminRequest.Recharge(request.getAmount(), request.getUpiReference(),
                            balances.getOrDefault(user.getUserId(), BigDecimal.ZERO))));
        }
        for (VehicleRequest request : changes) {
            waiting.add(new AdminRequest(Kind.VEHICLE, request.getId(), request.getCreatedAt(),
                    name(userById.get(request.getUserId())), details(request, vehicleById.get(request.getVehicleId()),
                            name(userById.get(request.getNewOwnerUserId())))));
        }
        for (ProfileUpdateRequest request : profiles) {
            waiting.add(new AdminRequest(Kind.PROFILE, request.getId(), request.getCreatedAt(),
                    name(userById.get(request.getUserId())), request));
        }
        for (DataAnomaly alert : alerts) {
            Vehicle vehicle = vehicleById.get(alert.getVehicleId());
            waiting.add(new AdminRequest(Kind.ALERT, alert.getId(), alert.getLastSeenAt(),
                    vehicle == null ? null : name(vehicle.getUser()),
                    new AdminRequest.Alert(alert.getAnomalyType(), vehicle == null ? null : vehicle.getVehicleNumber(),
                            alert.getDescription(), alert.getOccurrences(), alert.getDetectedAt())));
        }
        for (Bill bill : unpaid) {
            waiting.add(new AdminRequest(Kind.PAYMENT, bill.getBillId(), bill.getCreatedAt(),
                    name(userById.get(bill.getUserId())),
                    new AdminRequest.Payment(bill.getTotalAmount(), bill.getBillMonth(), bill.getDueDate(),
                            bill.getStatus() == BillStatus.OVERDUE,
                            balances.getOrDefault(bill.getUserId(), BigDecimal.ZERO))));
        }
        return waiting;
    }

    private AdminRequest.VehicleChange details(VehicleRequest request, Vehicle vehicle, String newOwner) {
        boolean adding = request.getRequestType() == VehicleRequest.RequestType.ADD;
        boolean selling = request.getRequestType() == VehicleRequest.RequestType.SELL;
        return new AdminRequest.VehicleChange(request.getRequestType(),
                vehicle == null ? null : vehicle.getVehicleNumber(), vehicle == null ? null : vehicle.getVehicleType(),
                request.getRequestedVehicleNumber(), request.getRequestedVehicleType(), request.getReason(),
                adding ? vehicles.findByUser_UserId(request.getUserId()).stream()
                        .filter(other -> !"SCRAPPED".equals(other.getStatus())).count() : null,
                selling ? newOwner : null,
                selling ? BillService.totalToll(usage.findByUserIdAndVehicleIdAndBillIdIsNull(
                        request.getUserId(), request.getVehicleId())) : null);
    }

    private static String name(User user) {
        return user == null ? null : user.getName();
    }

    private static Set<Long> ids(Stream<Long> ids) {
        return ids.filter(Objects::nonNull).collect(Collectors.toCollection(HashSet::new));
    }

    private static <T> Map<Long, T> byId(List<T> found, Function<T, Long> id) {
        return found.stream().collect(Collectors.toMap(id, Function.identity()));
    }
}
