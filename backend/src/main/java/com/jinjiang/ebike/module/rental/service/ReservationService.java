package com.jinjiang.ebike.module.rental.service;

import java.time.LocalDateTime;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.rental.dto.ReservationCreateRequest;
import com.jinjiang.ebike.module.rental.dto.ReservationVO;
import com.jinjiang.ebike.module.rental.entity.BizReservation;
import com.jinjiang.ebike.module.rental.mapper.BizRentalMapper;
import com.jinjiang.ebike.module.rental.mapper.BizReservationMapper;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

@Service
public class ReservationService {

	public static final String STATUS_ACTIVE = "ACTIVE";

	public static final String STATUS_CANCELLED = "CANCELLED";

	public static final String STATUS_EXPIRED = "EXPIRED";

	public static final String STATUS_CONVERTED = "CONVERTED";

	private final BizReservationMapper reservationMapper;

	private final BizRentalMapper rentalMapper;

	private final BizVehicleMapper vehicleMapper;

	private final BizAreaMapper areaMapper;

	private final long holdMinutes;

	public ReservationService(BizReservationMapper reservationMapper, BizRentalMapper rentalMapper,
			BizVehicleMapper vehicleMapper, BizAreaMapper areaMapper,
			@Value("${app.reservation.hold-minutes:15}") long holdMinutes) {
		this.reservationMapper = reservationMapper;
		this.rentalMapper = rentalMapper;
		this.vehicleMapper = vehicleMapper;
		this.areaMapper = areaMapper;
		this.holdMinutes = holdMinutes;
	}

	@Transactional
	public ReservationVO create(Long userId, ReservationCreateRequest request) {
		Long vehicleId = request.vehicleId();
		if (vehicleId == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "车辆 ID 不能为空");
		}
		if (request.areaId() != null && this.areaMapper.selectById(request.areaId()) == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "区域不存在");
		}
		BizVehicle vehicle = lockVehicle(vehicleId);
		if (vehicle == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		if (!"AVAILABLE".equals(vehicle.getStatus())) {
			throw new BusinessException(ErrorCode.CONFLICT, "车辆当前不可预约");
		}
		if (hasActiveReservation(vehicleId) || hasActiveRental(vehicleId)) {
			throw new BusinessException(ErrorCode.CONFLICT, "车辆已被预约或占用");
		}
		Long userActiveCount = this.reservationMapper
			.selectCount(new QueryWrapper<BizReservation>().eq("user_id", userId).eq("status", STATUS_ACTIVE));
		if (userActiveCount != null && userActiveCount > 0) {
			throw new BusinessException(ErrorCode.CONFLICT, "每人同时只能有 1 个有效预约");
		}
		LocalDateTime now = LocalDateTime.now();
		BizReservation reservation = new BizReservation();
		reservation.setUserId(userId);
		reservation.setVehicleId(vehicleId);
		reservation.setAreaId(request.areaId() != null ? request.areaId() : vehicle.getCurrentAreaId());
		reservation.setStatus(STATUS_ACTIVE);
		reservation.setReservedAt(now);
		reservation.setExpiresAt(now.plusMinutes(this.holdMinutes));
		reservation.setActiveVehicleId(vehicleId);
		this.reservationMapper.insert(reservation);
		UpdateWrapper<BizVehicle> update = new UpdateWrapper<>();
		update.eq("id", vehicleId).set("status", "RESERVED").set("status_updated_at", now);
		this.vehicleMapper.update(null, update);
		return toVO(reservation);
	}

	public PageResult<ReservationVO> list(Long userId, boolean canReadAll, PageQuery page, String status,
			Long vehicleId) {
		QueryWrapper<BizReservation> query = new QueryWrapper<>();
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
		long total = this.reservationMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<ReservationVO> list = this.reservationMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	@Transactional
	public ReservationVO cancel(Long userId, Long reservationId) {
		BizReservation reservation = this.reservationMapper
			.selectOne(new QueryWrapper<BizReservation>().eq("id", reservationId).last("FOR UPDATE"));
		if (reservation == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "预约不存在");
		}
		if (!userId.equals(reservation.getUserId())) {
			throw new BusinessException(ErrorCode.FORBIDDEN, "无权操作该预约");
		}
		if (!STATUS_ACTIVE.equals(reservation.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "预约已不是有效状态");
		}
		LocalDateTime now = LocalDateTime.now();
		UpdateWrapper<BizReservation> update = new UpdateWrapper<>();
		update.eq("id", reservationId)
			.set("status", STATUS_CANCELLED)
			.set("cancelled_at", now)
			.set("active_vehicle_id", null);
		this.reservationMapper.update(null, update);
		releaseVehicleIfIdle(reservation.getVehicleId(), now);
		reservation.setStatus(STATUS_CANCELLED);
		reservation.setCancelledAt(now);
		reservation.setActiveVehicleId(null);
		return toVO(reservation);
	}

	@Transactional
	public int expireDueReservations() {
		LocalDateTime now = LocalDateTime.now();
		List<BizReservation> due = this.reservationMapper
			.selectList(new QueryWrapper<BizReservation>().eq("status", STATUS_ACTIVE)
				.le("expires_at", now)
				.orderByAsc("id")
				.last("LIMIT 200"));
		int expired = 0;
		for (BizReservation reservation : due) {
			UpdateWrapper<BizReservation> update = new UpdateWrapper<>();
			update.eq("id", reservation.getId())
				.eq("status", STATUS_ACTIVE)
				.set("status", STATUS_EXPIRED)
				.set("active_vehicle_id", null);
			int updated = this.reservationMapper.update(null, update);
			if (updated > 0) {
				expired++;
				releaseVehicleIfIdle(reservation.getVehicleId(), now);
			}
		}
		return expired;
	}

	private BizVehicle lockVehicle(Long vehicleId) {
		return this.vehicleMapper.selectOne(new QueryWrapper<BizVehicle>().eq("id", vehicleId).last("FOR UPDATE"));
	}

	private boolean hasActiveReservation(Long vehicleId) {
		Long count = this.reservationMapper
			.selectCount(new QueryWrapper<BizReservation>().eq("active_vehicle_id", vehicleId));
		return count != null && count > 0;
	}

	private boolean hasActiveRental(Long vehicleId) {
		Long count = this.rentalMapper.selectCount(new QueryWrapper<com.jinjiang.ebike.module.rental.entity.BizRental>()
			.eq("active_vehicle_id", vehicleId));
		return count != null && count > 0;
	}

	private void releaseVehicleIfIdle(Long vehicleId, LocalDateTime now) {
		if (hasActiveRental(vehicleId)) {
			return;
		}
		UpdateWrapper<BizVehicle> update = new UpdateWrapper<>();
		update.eq("id", vehicleId).eq("status", "RESERVED").set("status", "AVAILABLE").set("status_updated_at", now);
		this.vehicleMapper.update(null, update);
	}

	private ReservationVO toVO(BizReservation reservation) {
		return new ReservationVO(reservation.getId(), reservation.getUserId(), reservation.getVehicleId(),
				reservation.getAreaId(), reservation.getStatus(), reservation.getReservedAt(),
				reservation.getExpiresAt(), reservation.getCancelledAt(), reservation.getConvertedAt());
	}

}
