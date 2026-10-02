
package com.campus.ev.service;

import com.campus.ev.entity.ParkingLot;
import com.campus.ev.repository.ParkingLotRepository;
import com.campus.ev.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ParkingLotService {
    private final ParkingLotRepository parkingLotRepository;
    private final VehicleRepository vehicleRepository;

    public List<ParkingLot> getAllParkingLots() {
        List<ParkingLot> parkingLots = parkingLotRepository.findAll();
        // 动态计算每个停车点的已占用车位
        parkingLots.forEach(parkingLot -> {
            Long count = vehicleRepository.countByParkingLotId(parkingLot.getId());
            System.out.println("停车点: " + parkingLot.getName() + " (ID: " + parkingLot.getId() + ") - 车辆数: " + count);
            parkingLot.setOccupiedSpaces(count != null ? count.intValue() : 0);
        });
        System.out.println("所有停车点: " + parkingLots);
        return parkingLots;
    }

    public Optional<ParkingLot> getParkingLotById(Long id) {
        Optional<ParkingLot> parkingLotOpt = parkingLotRepository.findById(id);
        if (parkingLotOpt.isPresent()) {
            ParkingLot parkingLot = parkingLotOpt.get();
            Long count = vehicleRepository.countByParkingLotId(parkingLot.getId());
            parkingLot.setOccupiedSpaces(count != null ? count.intValue() : 0);
            return Optional.of(parkingLot);
        }
        return parkingLotOpt;
    }

    @Transactional
    public ParkingLot createParkingLot(ParkingLot parkingLot) {
        // 创建时不需要设置occupiedSpaces，因为它会根据车辆动态计算
        parkingLot.setOccupiedSpaces(0);
        return parkingLotRepository.save(parkingLot);
    }

    @Transactional
    public ParkingLot updateParkingLot(Long id, ParkingLot parkingLotDetails) {
        ParkingLot parkingLot = parkingLotRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("停车点不存在"));
        parkingLot.setName(parkingLotDetails.getName());
        parkingLot.setLocation(parkingLotDetails.getLocation());
        parkingLot.setTotalSpaces(parkingLotDetails.getTotalSpaces());
        // 不更新occupiedSpaces，因为它会根据车辆动态计算
        parkingLot.setDescription(parkingLotDetails.getDescription());
        parkingLot.setLatitude(parkingLotDetails.getLatitude());
        parkingLot.setLongitude(parkingLotDetails.getLongitude());
        ParkingLot savedParkingLot = parkingLotRepository.save(parkingLot);
        // 重新计算并设置occupiedSpaces
        Long count = vehicleRepository.countByParkingLotId(savedParkingLot.getId());
        savedParkingLot.setOccupiedSpaces(count != null ? count.intValue() : 0);
        return savedParkingLot;
    }

    @Transactional
    public void deleteParkingLot(Long id) {
        parkingLotRepository.deleteById(id);
    }
}
