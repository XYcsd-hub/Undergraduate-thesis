package com.campus.ev.service;

import com.campus.ev.entity.*;
import com.campus.ev.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class GeofenceService {
    private final GeofenceRepository geofenceRepository;
    private final ViolationRepository violationRepository;

    public List<Geofence> getAllGeofences() {
        return geofenceRepository.findAll();
    }

    public Optional<Geofence> getGeofenceById(Long id) {
        return geofenceRepository.findById(id);
    }

    public List<Geofence> getGeofencesByType(Geofence.GeofenceType type) {
        return geofenceRepository.findByType(type);
    }

    public List<Geofence> searchGeofences(String name) {
        return geofenceRepository.findByNameContaining(name);
    }

    @Transactional
    public Geofence createGeofence(Geofence geofence) {
        return geofenceRepository.save(geofence);
    }

    @Transactional
    public Geofence updateGeofence(Long id, Geofence geofenceDetails) {
        Geofence geofence = geofenceRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("电子围栏不存在"));
        geofence.setName(geofenceDetails.getName());
        geofence.setType(geofenceDetails.getType());
        geofence.setCoordinates(geofenceDetails.getCoordinates());
        geofence.setCenterLatitude(geofenceDetails.getCenterLatitude());
        geofence.setCenterLongitude(geofenceDetails.getCenterLongitude());
        geofence.setRadius(geofenceDetails.getRadius());
        geofence.setColor(geofenceDetails.getColor());
        geofence.setDescription(geofenceDetails.getDescription());
        return geofenceRepository.save(geofence);
    }

    @Transactional
    public void deleteGeofence(Long id) {
        geofenceRepository.deleteById(id);
    }

    public boolean isPointInGeofence(Double lat, Double lng, Geofence geofence) {
        if (geofence.getCenterLatitude() == null || geofence.getCenterLongitude() == null || geofence.getRadius() == null) {
            return false;
        }
        double distance = calculateDistance(lat, lng, geofence.getCenterLatitude(), geofence.getCenterLongitude());
        return distance <= geofence.getRadius();
    }

    public List<Geofence> checkPointGeofences(Double lat, Double lng) {
        List<Geofence> allGeofences = geofenceRepository.findAll();
        List<Geofence> matchedGeofences = new ArrayList<>();
        for (Geofence geofence : allGeofences) {
            if (isPointInGeofence(lat, lng, geofence)) {
                matchedGeofences.add(geofence);
            }
        }
        return matchedGeofences;
    }

    public Geofence.GeofenceType checkParkingViolation(Double lat, Double lng) {
        List<Geofence> forbiddenGeofences = geofenceRepository.findByType(Geofence.GeofenceType.PARKING_FORBIDDEN);
        for (Geofence geofence : forbiddenGeofences) {
            if (isPointInGeofence(lat, lng, geofence)) {
                return Geofence.GeofenceType.PARKING_FORBIDDEN;
            }
        }
        return null;
    }

    private double calculateDistance(double lat1, double lng1, double lat2, double lng2) {
        final int R = 6371;
        double latDistance = Math.toRadians(lat2 - lat1);
        double lngDistance = Math.toRadians(lng2 - lng1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lngDistance / 2) * Math.sin(lngDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c * 1000;
    }

    public Map<String, Object> getGeofenceStatistics(Long geofenceId) {
        Geofence geofence = geofenceRepository.findById(geofenceId)
                .orElseThrow(() -> new RuntimeException("电子围栏不存在"));
        List<Violation> violations = violationRepository.findAll();

        Map<String, Object> stats = new HashMap<>();
        stats.put("geofenceName", geofence.getName());
        stats.put("geofenceType", geofence.getType());
        stats.put("totalViolations", violations.size());

        return stats;
    }
}