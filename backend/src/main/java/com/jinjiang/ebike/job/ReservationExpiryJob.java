package com.jinjiang.ebike.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.jinjiang.ebike.module.rental.service.ReservationService;

/**
 * Releases expired active reservations. Disabled in tests via
 * app.reservation.expire-job-enabled=false.
 */
@Component
@ConditionalOnProperty(name = "app.reservation.expire-job-enabled", havingValue = "true", matchIfMissing = true)
public class ReservationExpiryJob {

	private static final Logger log = LoggerFactory.getLogger(ReservationExpiryJob.class);

	private final ReservationService reservationService;

	public ReservationExpiryJob(ReservationService reservationService) {
		this.reservationService = reservationService;
	}

	@Scheduled(fixedDelayString = "${app.reservation.expire-interval-ms:30000}",
			initialDelayString = "${app.reservation.expire-initial-delay-ms:30000}")
	public void expire() {
		try {
			int expired = this.reservationService.expireDueReservations();
			if (expired > 0) {
				log.info("Expired {} reservation(s)", expired);
			}
		}
		catch (RuntimeException ex) {
			log.error("Reservation expiry job failed", ex);
		}
	}

}
