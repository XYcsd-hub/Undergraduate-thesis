package com.jinjiang.ebike.job;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.jinjiang.ebike.module.area.entity.BizArea;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.vehicle.dto.VehicleStatusUpdateRequest;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;
import com.jinjiang.ebike.module.vehicle.service.VehicleService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class VehicleSimulationJobTest {

	@Test
	void simulateUpdatesAvailableVehicleNearAreaCenterWithSimulatedSource() {
		BizVehicleMapper vehicleMapper = mock(BizVehicleMapper.class);
		BizAreaMapper areaMapper = mock(BizAreaMapper.class);
		VehicleService vehicleService = mock(VehicleService.class);

		BizVehicle available = new BizVehicle();
		available.setId(11L);
		available.setVehicleNo("SIM-1");
		available.setStatus("AVAILABLE");
		available.setCurrentAreaId(5L);
		available.setBatteryLevel(50);
		available.setFaultFlag(0);
		BizVehicle noArea = new BizVehicle();
		noArea.setId(12L);
		noArea.setStatus("AVAILABLE");
		noArea.setCurrentAreaId(null);
		when(vehicleMapper.selectList(any())).thenReturn(List.of(available, noArea));

		BizArea area = new BizArea();
		area.setId(5L);
		area.setCenterLng(new BigDecimal("103.8706"));
		area.setCenterLat(new BigDecimal("30.2178"));
		when(areaMapper.selectById(5L)).thenReturn(area);

		VehicleSimulationJob job = new VehicleSimulationJob(vehicleMapper, areaMapper, vehicleService);
		job.simulate();

		ArgumentCaptor<VehicleStatusUpdateRequest> captor = ArgumentCaptor.forClass(VehicleStatusUpdateRequest.class);
		verify(vehicleService).updateStatus(eq(11L), captor.capture());
		verifyNoMoreInteractions(vehicleService);
		VehicleStatusUpdateRequest request = captor.getValue();
		assertEquals("SIMULATED", request.dataSource());
		assertEquals(0, request.faultFlag());
		assertNotNull(request.reportedAt());
		assertTrue(request.batteryLevel() >= 49 && request.batteryLevel() <= 50);
		assertTrue(request.longitude().doubleValue() >= 103.8704 && request.longitude().doubleValue() <= 103.8708);
		assertTrue(request.latitude().doubleValue() >= 30.2176 && request.latitude().doubleValue() <= 30.2180);
	}

	@Test
	void simulateSkipsVehicleWhoseAreaIsMissing() {
		BizVehicleMapper vehicleMapper = mock(BizVehicleMapper.class);
		BizAreaMapper areaMapper = mock(BizAreaMapper.class);
		VehicleService vehicleService = mock(VehicleService.class);
		BizVehicle vehicle = new BizVehicle();
		vehicle.setId(21L);
		vehicle.setStatus("AVAILABLE");
		vehicle.setCurrentAreaId(9L);
		when(vehicleMapper.selectList(any())).thenReturn(List.of(vehicle));
		when(areaMapper.selectById(9L)).thenReturn(null);

		new VehicleSimulationJob(vehicleMapper, areaMapper, vehicleService).simulate();

		verifyNoInteractions(vehicleService);
	}

}
