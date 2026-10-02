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
public class AccidentService {
    private final AccidentRepository accidentRepository;

    private String generateAccidentNumber() {
        return "ACC" + System.currentTimeMillis();
    }

    public List<Accident> getAllAccidents() {
        return accidentRepository.findAll();
    }

    public Optional<Accident> getAccidentById(Long id) {
        return accidentRepository.findById(id);
    }

    public Optional<Accident> getAccidentByNumber(String accidentNumber) {
        return accidentRepository.findByAccidentNumber(accidentNumber);
    }

    public List<Accident> getAccidentsByStatus(Accident.AccidentStatus status) {
        return accidentRepository.findByStatus(status);
    }

    public List<Accident> getAccidentsByVehicle(Long vehicleId) {
        return accidentRepository.findByVehicleId(vehicleId);
    }

    public List<Accident> getAccidentsByDateRange(LocalDateTime start, LocalDateTime end) {
        return accidentRepository.findByDateRange(start, end);
    }

    @Transactional
    public Accident createAccident(Accident accident) {
        if (accident.getAccidentNumber() == null) {
            accident.setAccidentNumber(generateAccidentNumber());
        }
        return accidentRepository.save(accident);
    }

    @Transactional
    public Accident updateAccident(Long id, Accident accidentDetails) {
        Accident accident = accidentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("事故记录不存在"));
        accident.setType(accidentDetails.getType());
        accident.setStatus(accidentDetails.getStatus());
        accident.setDescription(accidentDetails.getDescription());
        accident.setCauseAnalysis(accidentDetails.getCauseAnalysis());
        accident.setResponsibility(accidentDetails.getResponsibility());
        accident.setLiabilityPercentage(accidentDetails.getLiabilityPercentage());
        accident.setDamageAssessment(accidentDetails.getDamageAssessment());
        accident.setEstimatedCost(accidentDetails.getEstimatedCost());
        accident.setActualCost(accidentDetails.getActualCost());
        accident.setInsuranceClaimNumber(accidentDetails.getInsuranceClaimNumber());
        accident.setInsuranceProcessed(accidentDetails.getInsuranceProcessed());
        accident.setHandlingResult(accidentDetails.getHandlingResult());
        return accidentRepository.save(accident);
    }

    @Transactional
    public Accident updateAccidentStatus(Long id, Accident.AccidentStatus status) {
        Accident accident = accidentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("事故记录不存在"));
        accident.setStatus(status);
        return accidentRepository.save(accident);
    }

    public Long countByStatus(Accident.AccidentStatus status) {
        return accidentRepository.countByStatus(status);
    }

    public Map<String, Long> getAccidentStatistics() {
        List<Object[]> results = accidentRepository.countByType();
        Map<String, Long> stats = new HashMap<>();
        for (Object[] result : results) {
            stats.put(((Accident.AccidentType) result[0]).name(), (Long) result[1]);
        }
        return stats;
    }

    @Transactional
    public void deleteAccident(Long id) {
        accidentRepository.deleteById(id);
    }
}