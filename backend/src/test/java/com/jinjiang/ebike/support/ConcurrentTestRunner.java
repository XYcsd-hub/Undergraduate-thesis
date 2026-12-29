package com.jinjiang.ebike.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;

/**
 * Runs the same business operation concurrently and counts successful calls versus
 * state-conflict rejections (INVALID_STATE).
 */
public final class ConcurrentTestRunner {

	private ConcurrentTestRunner() {
	}

	public static int[] run(int threads, Callable<Void> task) throws Exception {
		ExecutorService executor = Executors.newFixedThreadPool(threads);
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch start = new CountDownLatch(1);
		AtomicInteger success = new AtomicInteger();
		AtomicInteger conflicts = new AtomicInteger();
		List<Future<Void>> futures = new ArrayList<>();
		try {
			for (int i = 0; i < threads; i++) {
				futures.add(executor.submit(() -> {
					ready.countDown();
					start.await(5, TimeUnit.SECONDS);
					try {
						task.call();
						success.incrementAndGet();
					}
					catch (BusinessException ex) {
						if (ex.getErrorCode() == ErrorCode.INVALID_STATE) {
							conflicts.incrementAndGet();
						}
						else {
							throw ex;
						}
					}
					return null;
				}));
			}
			if (!ready.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("并发线程未就绪");
			}
			start.countDown();
			for (Future<Void> future : futures) {
				future.get(20, TimeUnit.SECONDS);
			}
		}
		finally {
			executor.shutdownNow();
		}
		return new int[] { success.get(), conflicts.get() };
	}

}
