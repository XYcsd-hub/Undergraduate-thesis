package com.jinjiang.ebike.job;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.module.area.entity.BizArea;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.vehicle.dto.VehicleStatusUpdateRequest;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;
import com.jinjiang.ebike.module.vehicle.service.VehicleService;

/**
 * Development/demo simulator for vehicle status. Enabled only when
 * app.simulation.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "app.simulation.enabled", havingValue = "true")
public class VehicleSimulationJob {

	private static final Logger log = LoggerFactory.getLogger(VehicleSimulationJob.class);

	private final BizVehicleMapper vehicleMapper;

	private final BizAreaMapper areaMapper;

	private final VehicleService vehicleService;

	public VehicleSimulationJob(BizVehicleMapper vehicleMapper, BizAreaMapper areaMapper,
			VehicleService vehicleService) {
		this.vehicleMapper = vehicleMapper;
		this.areaMapper = areaMapper;
		this.vehicleService = vehicleService;
	}

	@Scheduled(fixedDelayString = "${app.simulation.interval-ms:5000}",
			initialDelayString = "${app.simulation.initial-delay-ms:15000}")
	public void simulate() {
		List<BizVehicle> vehicles = this.vehicleMapper
			.selectList(new QueryWrapper<BizVehicle>().eq("status", VehicleService.STATUS_AVAILABLE));
		for (BizVehicle vehicle : vehicles) {
			if (vehicle.getCurrentAreaId() == null) {
				continue;
			}
			BizArea area = this.areaMapper.selectById(vehicle.getCurrentAreaId());
			if (area == null || area.getCenterLng() == null || area.getCenterLat() == null) {
				continue;
			}
			double lng = area.getCenterLng().doubleValue() + ThreadLocalRandom.current().nextDouble(-0.0002, 0.0002);
			double lat = area.getCenterLat().doubleValue() + ThreadLocalRandom.current().nextDouble(-0.0002, 0.0002);
			int batteryLevel = vehicle.getBatteryLevel() == null ? 80 : vehicle.getBatteryLevel();
			batteryLevel = Math.max(0, batteryLevel - ThreadLocalRandom.current().nextInt(0, 2));
			if (batteryLevel <= 10) {
				batteryLevel = 80;
			}
			try {
				this.vehicleService.updateStatus(vehicle.getId(),
						new VehicleStatusUpdateRequest(BigDecimal.valueOf(lng).setScale(7, RoundingMode.HALF_UP),
								BigDecimal.valueOf(lat).setScale(7, RoundingMode.HALF_UP), batteryLevel,
								vehicle.getFaultFlag() == null ? 0 : vehicle.getFaultFlag(), vehicle.getFaultCode(),
								LocalDateTime.now(), "SIMULATED"));
			}
			catch (BusinessException ex) {
				log.warn("Vehicle simulation skipped vehicle {}, reason: {}", vehicle.getVehicleNo(), ex.getMessage());
			}
		}
	}

}
