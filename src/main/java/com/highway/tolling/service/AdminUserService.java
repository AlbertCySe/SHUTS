package com.highway.tolling.service;

import com.highway.tolling.dto.AdminUser;
import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.DataAnomaly;
import com.highway.tolling.model.User;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleRequest;
import com.highway.tolling.model.VehicleType;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.repository.BillRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.repository.VehicleRequestRepository;
import com.highway.tolling.repository.WalletRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** All users with their wallet, vehicles and unpaid bills, for the admin's Users page. */
@Service
public class AdminUserService {

    private final UserService userService;
    private final WalletRepository wallets;
    private final VehicleRepository vehicles;
    private final VehicleRequestRepository requests;
    private final BillRepository bills;
    private final HighwayUsageRepository usage;
    private final AlertService alertService;

    public AdminUserService(UserService userService, WalletRepository wallets, VehicleRepository vehicles,
            VehicleRequestRepository requests, BillRepository bills, HighwayUsageRepository usage, AlertService alertService) {
        this.userService = userService;
        this.wallets = wallets;
        this.vehicles = vehicles;
        this.requests = requests;
        this.bills = bills;
        this.usage = usage;
        this.alertService = alertService;
    }

    /** By name. Everything is loaded together, not one user at a time. */
    @Transactional(readOnly = true)
    public List<AdminUser> getAll() {
        List<User> users = userService.getAllUsers();
        Map<Long, BigDecimal> balances = wallets.findAll().stream()
                .collect(Collectors.toMap(wallet -> wallet.getUser().getUserId(), Wallet::getBalance));
        Map<Long, List<Vehicle>> owned = vehicles.findAll().stream().collect(Collectors.groupingBy(Vehicle::getOwnerId));
        Map<Long, List<VehicleRequest>> waiting = requests
                .findByStatusOrderByCreatedAtDesc(VehicleRequest.RequestStatus.PENDING).stream()
                .collect(Collectors.groupingBy(VehicleRequest::getUserId));
        Map<Long, List<Bill>> unpaid = bills.findUnpaid().stream().collect(Collectors.groupingBy(Bill::getUserId));
        Set<Long> driving = usage.findVehiclesDriving();
        Set<Long> withAlert = alertService.getOpen().stream().map(DataAnomaly::getVehicleId).collect(Collectors.toSet());

        return users.stream().sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER)).map(user -> {
            Long id = user.getUserId();
            return new AdminUser(id, user.getName(), user.getEmail(), user.getPhoneNumber(), user.getCreatedAt(),
                    user.isBlocked(), user.getPasswordHash() != null, balances.getOrDefault(id, BigDecimal.ZERO),
                    describe(owned.getOrDefault(id, List.of()), waiting.getOrDefault(id, List.of()), driving, withAlert),
                    unpaid.getOrDefault(id, List.of()).stream().map(bill -> new AdminUser.UnpaidBill(bill.getBillMonth(),
                            bill.getTotalAmount(), bill.getStatus() == BillStatus.OVERDUE)).toList());
        }).toList();
    }

    private static List<AdminUser.OwnVehicle> describe(List<Vehicle> owned, List<VehicleRequest> waiting,
            Set<Long> driving, Set<Long> withAlert) {
        List<AdminUser.OwnVehicle> all = new ArrayList<>();
        for (Vehicle vehicle : owned) {
            Long id = vehicle.getVehicleId();
            all.add(new AdminUser.OwnVehicle(id, vehicle.getVehicleNumber(), vehicle.getVehicleType(), vehicle.getStatus(),
                    driving.contains(id), withAlert.contains(id),
                    waiting.stream().filter(request -> id.equals(request.getVehicleId())).findFirst()
                            .map(VehicleRequest::getRequestType).orElse(null)));
        }
        for (VehicleRequest request : waiting) {
            if (request.getRequestType() == VehicleRequest.RequestType.ADD) {
                all.add(new AdminUser.OwnVehicle(null, request.getRequestedVehicleNumber(),
                        type(request.getRequestedVehicleType()), null, false, false,
                        VehicleRequest.RequestType.ADD));
            }
        }
        return all;
    }

    /** Requests hold the type as text, and old ones were not checked. */
    private static VehicleType type(String text) {
        return Stream.of(VehicleType.values()).filter(type -> text != null && type.name().equalsIgnoreCase(text.trim()))
                .findFirst().orElse(null);
    }
}
