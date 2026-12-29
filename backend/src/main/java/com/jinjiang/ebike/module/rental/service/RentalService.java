package com.jinjiang.ebike.module.rental.service;

import java.time.LocalDateTime;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.area.service.AreaGeofenceService;
import com.jinjiang.ebike.module.rental.dto.RentalCreateRequest;
import com.jinjiang.ebike.module.rental.dto.RentalFinishRequest;
import com.jinjiang.ebike.module.rental.dto.RentalFinishVO;
import com.jinjiang.ebike.module.rental.dto.RentalVO;
import com.jinjiang.ebike.module.rental.entity.BizRental;
import com.jinjiang.ebike.module.rental.entity.BizReservation;
import com.jinjiang.ebike.module.rental.mapper.BizRentalMapper;
import com.jinjiang.ebike.module.rental.mapper.BizReservationMapper;
import com.jinjiang.ebike.module.safety.entity.BizAlert;
import com.jinjiang.ebike.module.safety.mapper.BizAlertMapper;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

@Service
public class RentalService {

	public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";

	public static final String STATUS_COMPLETED = "COMPLETED";

	private static final List<String> ALLOWED_RETURN_AREAS = List.of("STATION", "PARKING", "CHARGING");

	private final BizRentalMapper rentalMapper;

	private final BizReservationMapper reservationMapper;

	private final BizVehicleMapper vehicleMapper;

	private final BizAlertMapper alertMapper;

	private final AreaGeofenceService geofenceService;

	public RentalService(BizRentalMapper rentalMapper, BizReservationMapper reservationMapper,
			BizVehicleMapper vehicleMapper, BizAlertMapper alertMapper, AreaGeofenceService geofenceService) {
		this.rentalMapper = rentalMapper;
		this.reservationMapper = reservationMapper;
		this.vehicleMapper = vehicleMapper;
		this.alertMapper = alertMapper;
		this.geofenceService = geofenceService;
	}

	@Transactional
	public RentalVO start(Long userId, RentalCreateRequest request) {
		Long vehicleId = request.vehicleId();
		if (vehicleId == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "车辆 ID 不能为空");
		}
		BizVehicle vehicle = lockVehicle(vehicleId);
		if (vehicle == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		Long userActiveRentals = this.rentalMapper
			.selectCount(new QueryWrapper<BizRental>().eq("user_id", userId).isNotNull("active_vehicle_id"));
		if (userActiveRentals != null && userActiveRentals > 0) {
			throw new BusinessException(ErrorCode.CONFLICT, "每人同时只能有 1 条进行中租车");
		}
		LocalDateTime now = LocalDateTime.now();
		Long reservationId = request.reservationId();
		if (reservationId != null) {
			BizReservation reservation = this.reservationMapper
				.selectOne(new QueryWrapper<BizReservation>().eq("id", reservationId).last("FOR UPDATE"));
			if (reservation == null) {
				throw new BusinessException(ErrorCode.NOT_FOUND, "预约不存在");
			}
			if (!userId.equals(reservation.getUserId())) {
				throw new BusinessException(ErrorCode.FORBIDDEN, "无权使用该预约");
			}
			if (!ReservationService.STATUS_ACTIVE.equals(reservation.getStatus())) {
				throw new BusinessException(ErrorCode.INVALID_STATE, "预约已不是有效状态");
			}
			if (!vehicleId.equals(reservation.getVehicleId())) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "预约车辆不匹配");
			}
			if (reservation.getExpiresAt() != null && reservation.getExpiresAt().isBefore(now)) {
				throw new BusinessException(ErrorCode.INVALID_STATE, "预约已过期");
			}
			if (!"RESERVED".equals(vehicle.getStatus())) {
				throw new BusinessException(ErrorCode.INVALID_STATE, "车辆状态不允许开始用车");
			}
			UpdateWrapper<BizReservation> reservationUpdate = new UpdateWrapper<>();
			reservationUpdate.eq("id", reservationId)
				.set("status", ReservationService.STATUS_CONVERTED)
				.set("converted_at", now)
				.set("active_vehicle_id", null);
			this.reservationMapper.update(null, reservationUpdate);
		}
		else {
			if (!"AVAILABLE".equals(vehicle.getStatus())) {
				throw new BusinessException(ErrorCode.CONFLICT, "车辆当前不可租用");
			}
			Long activeReservations = this.reservationMapper
				.selectCount(new QueryWrapper<BizReservation>().eq("active_vehicle_id", vehicleId));
			Long activeRentals = this.rentalMapper
				.selectCount(new QueryWrapper<BizRental>().eq("active_vehicle_id", vehicleId));
			if ((activeReservations != null && activeReservations > 0)
					|| (activeRentals != null && activeRentals > 0)) {
				throw new BusinessException(ErrorCode.CONFLICT, "车辆已被预约或占用");
			}
		}
		BizRental rental = new BizRental();
		rental.setUserId(userId);
		rental.setVehicleId(vehicleId);
		rental.setReservationId(reservationId);
		rental.setStartAreaId(vehicle.getCurrentAreaId());
		rental.setStartLng(vehicle.getLongitude());
		rental.setStartLat(vehicle.getLatitude());
		rental.setStartTime(now);
		rental.setStatus(STATUS_IN_PROGRESS);
		rental.setActiveVehicleId(vehicleId);
		this.rentalMapper.insert(rental);
		UpdateWrapper<BizVehicle> vehicleUpdate = new UpdateWrapper<>();
		vehicleUpdate.eq("id", vehicleId).set("status", "IN_USE").set("status_updated_at", now);
		this.vehicleMapper.update(null, vehicleUpdate);
		return toVO(rental);
	}

	@Transactional
	public RentalFinishVO finish(Long userId, Long rentalId, RentalFinishRequest request) {
		BizRental rental = this.rentalMapper
			.selectOne(new QueryWrapper<BizRental>().eq("id", rentalId).last("FOR UPDATE"));
		if (rental == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "租车记录不存在");
		}
		if (!userId.equals(rental.getUserId())) {
			throw new BusinessException(ErrorCode.FORBIDDEN, "无权操作该租车记录");
		}
		if (!STATUS_IN_PROGRESS.equals(rental.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "租车记录已结束");
		}
		if (request.longitude() == null || request.latitude() == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "归还位置不能为空");
		}
		Long allowedAreaId = this.geofenceService.findContainingAreaId(request.longitude(), request.latitude(),
				ALLOWED_RETURN_AREAS);
		Long violationAreaId = allowedAreaId == null ? this.geofenceService.findContainingAreaId(request.longitude(),
				request.latitude(), List.of("NO_PARKING")) : null;
		boolean withinAllowed = allowedAreaId != null;
		LocalDateTime now = LocalDateTime.now();
		UpdateWrapper<BizRental> rentalUpdate = new UpdateWrapper<>();
		rentalUpdate.eq("id", rentalId)
			.set("status", STATUS_COMPLETED)
			.set("end_area_id", allowedAreaId != null ? allowedAreaId : violationAreaId)
			.set("end_lng", request.longitude())
			.set("end_lat", request.latitude())
			.set("end_time", now)
			.set("active_vehicle_id", null);
		this.rentalMapper.update(null, rentalUpdate);
		UpdateWrapper<BizVehicle> vehicleUpdate = new UpdateWrapper<>();
		vehicleUpdate.eq("id", rental.getVehicleId())
			.set("status", "AVAILABLE")
			.set("current_area_id", allowedAreaId)
			.set("longitude", request.longitude())
			.set("latitude", request.latitude())
			.set("location_updated_at", now)
			.set("data_source", "MANUAL")
			.set("status_updated_at", now);
		this.vehicleMapper.update(null, vehicleUpdate);
		Long alertId = null;
		if (!withinAllowed) {
			BizAlert alert = new BizAlert();
			alert.setAlertType("ILLEGAL_PARKING");
			alert.setVehicleId(rental.getVehicleId());
			alert.setAreaId(violationAreaId);
			alert.setRentalId(rentalId);
			alert.setLongitude(request.longitude());
			alert.setLatitude(request.latitude());
			alert.setDetectedAt(now);
			alert.setDescription("归还位置不在允许停车区");
			alert.setStatus("OPEN");
			this.alertMapper.insert(alert);
			alertId = alert.getId();
		}
		BizRental updated = this.rentalMapper.selectById(rentalId);
		String message = withinAllowed ? "还车成功" : "还车位置不在允许停车区，已记录违规";
		return new RentalFinishVO(toVO(updated == null ? rental : updated), allowedAreaId, withinAllowed, alertId,
				message);
	}

	public PageResult<RentalVO> list(Long userId, boolean canReadAll, PageQuery page, String status, Long vehicleId) {
		QueryWrapper<BizRental> query = new QueryWrapper<>();
		if (!canReadAll) {
			query.eq("user_id", userId);
		}
		String normalizedStatus = status == null ? "" : status.trim();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		if (vehicleId != null) {
			query.eq("vehicle_id", vehicleId);
		}
		long total = this.rentalMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<RentalVO> list = this.rentalMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	private BizVehicle lockVehicle(Long vehicleId) {
		return this.vehicleMapper.selectOne(new QueryWrapper<BizVehicle>().eq("id", vehicleId).last("FOR UPDATE"));
	}

	private RentalVO toVO(BizRental rental) {
		return new RentalVO(rental.getId(), rental.getUserId(), rental.getVehicleId(), rental.getReservationId(),
				rental.getStatus(), rental.getStartAreaId(), rental.getStartLng(), rental.getStartLat(),
				rental.getStartTime(), rental.getEndAreaId(), rental.getEndLng(), rental.getEndLat(),
				rental.getEndTime());
	}

}
