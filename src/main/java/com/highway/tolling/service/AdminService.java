package com.highway.tolling.service;

import java.math.BigDecimal;
import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.repository.BillRepository;
import com.highway.tolling.repository.HighwayRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.repository.WalletRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * Admin Service
 * Provides administrative functions for monitoring and management
 */
@Service
public class AdminService {

    private final VehicleRepository vehicleRepository;
    private final WalletRepository walletRepository;
    private final BillRepository billRepository;
    private final HighwayRepository highwayRepository;
    private final HighwayUsageRepository highwayUsageRepository;

    @Autowired
    public AdminService(VehicleRepository vehicleRepository,
            WalletRepository walletRepository,
            BillRepository billRepository,
            HighwayRepository highwayRepository,
            HighwayUsageRepository highwayUsageRepository) {
        this.vehicleRepository = vehicleRepository;
        this.walletRepository = walletRepository;
        this.billRepository = billRepository;
        this.highwayRepository = highwayRepository;
        this.highwayUsageRepository = highwayUsageRepository;
    }

    /**
     * Get all vehicles in the system with user information
     * 
     * @return List of all vehicles with user details exposed
     */
    public List<java.util.Map<String, Object>> getAllVehicles() {
        List<Vehicle> vehicles = vehicleRepository.findAll();
        return vehicles.stream()
                .map(vehicle -> {
                    java.util.Map<String, Object> vehicleData = new java.util.HashMap<>();
                    vehicleData.put("vehicleId", vehicle.getVehicleId());
                    vehicleData.put("vehicleNumber", vehicle.getVehicleNumber());
                    vehicleData.put("vehicleType", vehicle.getVehicleType().toString());
                    vehicleData.put("registeredAt", vehicle.getRegisteredAt());
                    vehicleData.put("status", vehicle.getStatus());

                    // Include user information
                    if (vehicle.getUser() != null) {
                        vehicleData.put("userId", vehicle.getUser().getUserId());
                        vehicleData.put("userName", vehicle.getUser().getName());
                        vehicleData.put("userEmail", vehicle.getUser().getEmail());
                    } else {
                        vehicleData.put("userId", null);
                        vehicleData.put("userName", "N/A");
                        vehicleData.put("userEmail", "N/A");
                    }

                    return vehicleData;
                })
                .collect(Collectors.toList());
    }

    /**
     * Get all wallets with negative balance
     * 
     * @return List of wallets in deficit
     */
    public List<Wallet> getWalletsWithNegativeBalance() {
        List<Wallet> allWallets = walletRepository.findAll();
        return allWallets.stream()
                .filter(wallet -> wallet.getBalance().signum() < 0)
                .collect(Collectors.toList());
    }

    /**
     * Get all wallets in deficit (below minimum balance)
     * 
     * @return List of wallets in deficit
     */
    public List<Wallet> getWalletsInDeficit() {
        List<Wallet> allWallets = walletRepository.findAll();
        return allWallets.stream()
                .filter(Wallet::isInDeficit)
                .collect(Collectors.toList());
    }

    /**
     * Calculate total toll collected from all paid bills
     * 
     * @return Total amount collected
     */
    public BigDecimal getTotalTollCollected() {
        return billRepository.findByStatus(BillStatus.PAID).stream()
                .map(Bill::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Calculate total toll on bills that are not paid yet
     */
    public BigDecimal getTotalTollOutstanding() {
        return billRepository.findAll().stream()
                .filter(bill -> bill.getStatus() == BillStatus.PENDING || bill.getStatus() == BillStatus.OVERDUE)
                .map(Bill::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Get system statistics
     * 
     * @return AdminStats object with system statistics
     */
    public AdminStats getSystemStats() {
        long totalVehicles = vehicleRepository.count();
        long totalWallets = walletRepository.count();
        long totalBills = billRepository.count();
        BigDecimal totalTollCollected = getTotalTollCollected();
        long walletsInDeficit = getWalletsInDeficit().size();

        return new AdminStats(
                totalVehicles,
                totalWallets,
                totalBills,
                totalTollCollected,
                getTotalTollOutstanding(),
                walletsInDeficit);
    }


    /**
     * Populate sample highway usage data for all vehicles
     * This is used for testing the monthly billing system
     */
    public int populateSampleUsage() {
        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<Highway> highways = highwayRepository.findAll();
        
        if (vehicles.isEmpty() || highways.isEmpty()) {
            return 0;
        }

        Random random = new Random();
        List<HighwayUsage> sampleUsages = new ArrayList<>();
        YearMonth previousMonth = YearMonth.now().minusMonths(1);
        
        for (Vehicle vehicle : vehicles) {
            // Create 3-7 random usage sessions for each vehicle in the previous month
            int sessionsCount = 3 + random.nextInt(5);
            
            for (int i = 0; i < sessionsCount; i++) {
                Highway highway = highways.get(random.nextInt(highways.size()));
                
                // Random day in previous month
                int day = 1 + random.nextInt(previousMonth.lengthOfMonth());
                int hour = 8 + random.nextInt(12); // Between 8 AM and 8 PM
                
                LocalDateTime entryTime = previousMonth.atDay(day).atTime(hour, random.nextInt(60));
                LocalDateTime exitTime = entryTime.plusMinutes(20 + random.nextInt(100));
                
                double distance = 5.0 + (random.nextDouble() * 45.0); // 5km to 50km
                
                HighwayUsage usage = new HighwayUsage(
                    vehicle,
                    highway,
                    entryTime,
                    highway.getStartLatitude(),
                    highway.getStartLongitude()
                );
                usage.setExitTimestamp(exitTime);
                usage.setExitLatitude(highway.getEndLatitude());
                usage.setExitLongitude(highway.getEndLongitude());
                usage.setDistanceTraveled(distance);
                
                sampleUsages.add(usage);
            }
        }
        
        highwayUsageRepository.saveAll(sampleUsages);
        return sampleUsages.size();
    }


    /**
     * Get recent bills generated in the system
     * 
     * @return List of latest 20 bills
     */
    public List<Bill> getRecentBills() {
        return billRepository.findAll().stream()
                .sorted((b1, b2) -> b2.getBillId().compareTo(b1.getBillId()))
                .limit(20)
                .collect(Collectors.toList());
    }

    /**
     * Inner class to hold admin statistics
     */
    public static class AdminStats {
        private long totalVehicles;
        private long totalWallets;
        private long totalBills;
        private BigDecimal totalTollCollected;
        private BigDecimal totalTollOutstanding;
        private long walletsInDeficit;

        public AdminStats(long totalVehicles, long totalWallets, long totalBills,
                BigDecimal totalTollCollected, BigDecimal totalTollOutstanding, long walletsInDeficit) {
            this.totalVehicles = totalVehicles;
            this.totalWallets = totalWallets;
            this.totalBills = totalBills;
            this.totalTollCollected = totalTollCollected;
            this.totalTollOutstanding = totalTollOutstanding;
            this.walletsInDeficit = walletsInDeficit;
        }

        // Getters
        public long getTotalVehicles() {
            return totalVehicles;
        }

        public long getTotalWallets() {
            return totalWallets;
        }

        public long getTotalBills() {
            return totalBills;
        }

        public BigDecimal getTotalTollCollected() {
            return totalTollCollected;
        }

        public BigDecimal getTotalTollOutstanding() {
            return totalTollOutstanding;
        }

        public long getWalletsInDeficit() {
            return walletsInDeficit;
        }

        @Override
        public String toString() {
            return "AdminStats{" +
                    "totalVehicles=" + totalVehicles +
                    ", totalWallets=" + totalWallets +
                    ", totalBills=" + totalBills +
                    ", totalTollCollected=₹" + totalTollCollected +
                    ", totalTollOutstanding=₹" + totalTollOutstanding +
                    ", walletsInDeficit=" + walletsInDeficit +
                    '}';
        }
    }
}
