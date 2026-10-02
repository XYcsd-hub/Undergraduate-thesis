package com.campus.ev.repository;

import com.campus.ev.entity.Geofence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface GeofenceRepository extends JpaRepository<Geofence, Long> {
    List<Geofence> findByType(Geofence.GeofenceType type);
    List<Geofence> findByNameContaining(String name);
}