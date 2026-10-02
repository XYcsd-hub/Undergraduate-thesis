package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.WorkOrder;
import com.campus.ev.service.WorkOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/work-orders")
@RequiredArgsConstructor
public class WorkOrderController {
    private final WorkOrderService workOrderService;

    @GetMapping
    public ApiResponse<List<WorkOrder>> getAllWorkOrders() {
        return ApiResponse.success(workOrderService.getAllWorkOrders());
    }

    @GetMapping("/{id}")
    public ApiResponse<WorkOrder> getWorkOrderById(@PathVariable Long id) {
        return workOrderService.getWorkOrderById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("工单不存在"));
    }

    @GetMapping("/number/{orderNumber}")
    public ApiResponse<WorkOrder> getWorkOrderByNumber(@PathVariable String orderNumber) {
        return workOrderService.getWorkOrderByNumber(orderNumber)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("工单不存在"));
    }

    @GetMapping("/status/{status}")
    public ApiResponse<List<WorkOrder>> getWorkOrdersByStatus(@PathVariable String status) {
        WorkOrder.OrderStatus orderStatus = WorkOrder.OrderStatus.valueOf(status.toUpperCase());
        return ApiResponse.success(workOrderService.getWorkOrdersByStatus(orderStatus));
    }

    @GetMapping("/type/{type}")
    public ApiResponse<List<WorkOrder>> getWorkOrdersByType(@PathVariable String type) {
        WorkOrder.OrderType orderType = WorkOrder.OrderType.valueOf(type.toUpperCase());
        return ApiResponse.success(workOrderService.getWorkOrdersByType(orderType));
    }

    @GetMapping("/personnel/{personnelId}")
    public ApiResponse<List<WorkOrder>> getWorkOrdersByPersonnel(@PathVariable Long personnelId) {
        return ApiResponse.success(workOrderService.getWorkOrdersByPersonnel(personnelId));
    }

    @GetMapping("/date-range")
    public ApiResponse<List<WorkOrder>> getWorkOrdersByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ApiResponse.success(workOrderService.getWorkOrdersByDateRange(start, end));
    }

    @GetMapping("/statistics")
    public ApiResponse<Map<String, Long>> getWorkOrderStatistics() {
        return ApiResponse.success(workOrderService.getWorkOrderStatistics());
    }

    @PostMapping
    public ApiResponse<WorkOrder> createWorkOrder(@RequestBody WorkOrder workOrder) {
        return ApiResponse.success("工单创建成功", workOrderService.createWorkOrder(workOrder));
    }

    @PostMapping("/{id}/assign")
    public ApiResponse<WorkOrder> assignWorkOrder(
            @PathVariable Long id,
            @RequestParam Long personnelId) {
        return ApiResponse.success("工单分配成功", workOrderService.assignWorkOrder(id, personnelId));
    }

    @PostMapping("/{id}/accept")
    public ApiResponse<WorkOrder> acceptWorkOrder(@PathVariable Long id) {
        return ApiResponse.success("工单已接单", workOrderService.acceptWorkOrder(id));
    }

    @PostMapping("/{id}/start")
    public ApiResponse<WorkOrder> startExecution(@PathVariable Long id) {
        return ApiResponse.success("工单开始执行", workOrderService.startExecution(id));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<WorkOrder> completeWorkOrder(
            @PathVariable Long id,
            @RequestParam(required = false) String evaluation,
            @RequestParam(required = false) Integer rating) {
        return ApiResponse.success("工单已完成", workOrderService.completeWorkOrder(id, evaluation, rating));
    }

    @PostMapping("/{id}/exception")
    public ApiResponse<WorkOrder> handleException(
            @PathVariable Long id,
            @RequestParam String reason) {
        return ApiResponse.success("异常已记录", workOrderService.handleException(id, reason));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<WorkOrder> cancelWorkOrder(@PathVariable Long id) {
        return ApiResponse.success("工单已取消", workOrderService.cancelWorkOrder(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteWorkOrder(@PathVariable Long id) {
        workOrderService.deleteWorkOrder(id);
        return ApiResponse.success("工单删除成功", null);
    }
}