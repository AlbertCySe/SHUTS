package com.highway.tolling.controller;

import com.highway.tolling.dto.AdminRequest;
import com.highway.tolling.service.AdminRequestService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The admin's first page */
@RestController
public class AdminRequestController {

    private final AdminRequestService service;

    public AdminRequestController(AdminRequestService service) {
        this.service = service;
    }

    /** GET /api/admin/requests — recharges, vehicle and profile requests, alerts and failed payments */
    @GetMapping("/api/admin/requests")
    public List<AdminRequest> getWaiting() {
        return service.getWaiting();
    }
}
