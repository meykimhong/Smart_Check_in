package com.uc.systemcheckin.api;

import com.uc.systemcheckin.service.CheckInService;
import com.uc.systemcheckin.service.Views.ScanResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Called by the frontend scanner page after the camera decodes a QR code.
 * POST /api/scan   {"text":"66-220171","action":"check-in"|"check-out"}   (action defaults to check-in)
 * "text" may be the plain student id, the compact JSON payload or a vCard.
 */
@RestController
@RequestMapping("/api")
public class ScanApiController {

    private final CheckInService checkIn;

    public ScanApiController(CheckInService checkIn) {
        this.checkIn = checkIn;
    }

    @PostMapping("/scan")
    public ScanResult scan(@RequestBody Map<String, String> body) {
        return checkIn.process(body.get("text"), body.get("action"));
    }
}
