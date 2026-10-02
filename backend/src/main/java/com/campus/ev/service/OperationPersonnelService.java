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
public class OperationPersonnelService {
    private final OperationPersonnelRepository personnelRepository;

    public List<OperationPersonnel> getAllPersonnel() {
        return personnelRepository.findAll();
    }

    public Optional<OperationPersonnel> getPersonnelById(Long id) {
        return personnelRepository.findById(id);
    }

    public Optional<OperationPersonnel> getPersonnelByEmployeeNumber(String employeeNumber) {
        return personnelRepository.findByEmployeeNumber(employeeNumber);
    }

    public List<OperationPersonnel> getPersonnelByStatus(OperationPersonnel.PersonnelStatus status) {
        return personnelRepository.findByStatus(status);
    }

    public List<OperationPersonnel> getPersonnelByArea(String area) {
        return personnelRepository.findByOperationArea(area);
    }

    public List<OperationPersonnel> getAvailablePersonnelByArea(String area) {
        return personnelRepository.findAvailableByArea(area);
    }

    @Transactional
    public OperationPersonnel createPersonnel(OperationPersonnel personnel) {
        if (personnel.getEmployeeNumber() == null) {
            personnel.setEmployeeNumber("EP" + System.currentTimeMillis());
        }
        return personnelRepository.save(personnel);
    }

    @Transactional
    public OperationPersonnel updatePersonnel(Long id, OperationPersonnel personnelDetails) {
        OperationPersonnel personnel = personnelRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("运维人员不存在"));
        personnel.setName(personnelDetails.getName());
        personnel.setPhone(personnelDetails.getPhone());
        personnel.setOperationArea(personnelDetails.getOperationArea());
        personnel.setShiftSchedule(personnelDetails.getShiftSchedule());
        return personnelRepository.save(personnel);
    }

    @Transactional
    public OperationPersonnel updatePersonnelStatus(Long id, OperationPersonnel.PersonnelStatus status) {
        OperationPersonnel personnel = personnelRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("运维人员不存在"));
        personnel.setStatus(status);
        return personnelRepository.save(personnel);
    }

    @Transactional
    public void deletePersonnel(Long id) {
        personnelRepository.deleteById(id);
    }

    public Long countByStatus(OperationPersonnel.PersonnelStatus status) {
        return personnelRepository.countByStatus(status);
    }

    public Map<String, Long> getPersonnelStatistics() {
        Map<String, Long> stats = new HashMap<>();
        for (OperationPersonnel.PersonnelStatus status : OperationPersonnel.PersonnelStatus.values()) {
            stats.put(status.name(), personnelRepository.countByStatus(status));
        }
        return stats;
    }
}