package com.lyrashop.order.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

import com.lyrashop.order.dto.OrderResponse;
import com.lyrashop.order.dto.UpdateOrderStatusRequest;
import com.lyrashop.order.dto.UpdateTrackingRequest;
import com.lyrashop.order.dto.TrackingEventRequest;
import com.lyrashop.order.dto.CancelOrderRequest;
import com.lyrashop.order.dto.RefundOrderRequest;
import com.lyrashop.order.dto.RefundResponse;
import com.lyrashop.order.dto.ReturnDecisionRequest;
import com.lyrashop.order.dto.ReturnRequestResponse;
import com.lyrashop.order.service.OrderNotFoundException;
import com.lyrashop.order.service.OrderService;
import com.lyrashop.common.dto.PageResponse;
import com.lyrashop.common.web.AdminPageable;
import com.lyrashop.order.entity.OrderStatus;
import com.lyrashop.order.entity.PaymentStatus;
import com.lyrashop.order.entity.DeliveryAction;
import com.lyrashop.order.dto.DeliveryActionRequest;

import jakarta.validation.Valid;

@Validated
@RestController
@RequestMapping("/api/v1/admin/orders")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public List<OrderResponse> list() {
        return orderService.listAll();
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @GetMapping(path = "/page", produces = MediaType.APPLICATION_JSON_VALUE)
    public PageResponse<OrderResponse> page(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "desc") String direction
    ) {
        var result = orderService.pageAll(query, status, paymentStatus, AdminPageable.of(
                page, size, sort, direction,
                java.util.Set.of("totalAmount", "status", "paymentStatus", "createdAt", "paidAt", "updatedAt"),
                "createdAt"));
        return PageResponse.from(result, result.getContent());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @GetMapping(path = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse get(@PathVariable String id) {
        return orderService.get(orderId(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @PutMapping(path = "/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse updateStatus(
            @PathVariable String id,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        return orderService.updateStatus(orderId(id), request.status());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER')")
    @PostMapping(path = "/{id}/sepay/confirm-payment", produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse confirmSepayPayment(@PathVariable String id) {
        return orderService.confirmSepayPayment(orderId(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @PutMapping(path = "/{id}/cancel", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse cancel(@PathVariable String id, @Valid @RequestBody CancelOrderRequest request) {
        return orderService.cancelForAdmin(orderId(id), request.reason());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER')")
    @PostMapping(path = "/{id}/delivery/fail", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse deliveryFailed(@PathVariable String id, @Valid @RequestBody DeliveryActionRequest request) {
        return orderService.updateDelivery(orderId(id), DeliveryAction.FAIL, request.reason());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER')")
    @PostMapping(path = "/{id}/delivery/retry", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse retryDelivery(@PathVariable String id, @Valid @RequestBody DeliveryActionRequest request) {
        return orderService.updateDelivery(orderId(id), DeliveryAction.RETRY, request.reason());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER')")
    @PostMapping(path = "/{id}/delivery/return-to-shop", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse returnToShop(@PathVariable String id, @Valid @RequestBody DeliveryActionRequest request) {
        return orderService.updateDelivery(orderId(id), DeliveryAction.RETURN_TO_SHOP, request.reason());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER')")
    @PostMapping(path = "/{id}/delivery/receive-return", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse receiveDeliveryReturn(@PathVariable String id, @Valid @RequestBody DeliveryActionRequest request) {
        return orderService.updateDelivery(orderId(id), DeliveryAction.RECEIVE_RETURN, request.reason());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @GetMapping(path = "/return-requests", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<ReturnRequestResponse> returnRequests() {
        return orderService.listReturnRequestsForAdmin();
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @GetMapping(path = "/return-requests/page", produces = MediaType.APPLICATION_JSON_VALUE)
    public PageResponse<ReturnRequestResponse> returnRequestsPage(@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size,@RequestParam(required=false) String query,
            @RequestParam(required=false) String status,@RequestParam(defaultValue="createdAt") String sort,
            @RequestParam(defaultValue="desc") String direction){var result=orderService.pageReturnRequestsForAdmin(query,status,AdminPageable.of(page,size,sort,direction,java.util.Set.of("status","createdAt","updatedAt"),"createdAt"));return PageResponse.from(result,result.getContent());}

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @GetMapping(path = "/{id}/return-request", produces = MediaType.APPLICATION_JSON_VALUE)
    public ReturnRequestResponse returnRequest(@PathVariable String id) {
        return orderService.getReturnRequestForAdmin(orderId(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @PutMapping(path = "/{id}/return-request/approve", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ReturnRequestResponse approveReturn(@PathVariable String id,
            @Valid @RequestBody ReturnDecisionRequest request) {
        return orderService.approveReturn(orderId(id), request.note());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @PutMapping(path = "/{id}/return-request/reject", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ReturnRequestResponse rejectReturn(@PathVariable String id,
            @Valid @RequestBody ReturnDecisionRequest request) {
        return orderService.rejectReturn(orderId(id), request.note());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @PutMapping(path = "/{id}/return-request/receive", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ReturnRequestResponse receiveReturn(@PathVariable String id,
            @Valid @RequestBody ReturnDecisionRequest request) {
        return orderService.receiveReturn(orderId(id), request.note());
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @PostMapping(path = "/{id}/refunds", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public RefundResponse refund(Authentication authentication, @PathVariable String id,
            @Valid @RequestBody RefundOrderRequest request) {
        return orderService.refundOrder(orderId(id), UUID.fromString(authentication.getName()), request);
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @GetMapping(path = "/{id}/refunds", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<RefundResponse> refunds(@PathVariable String id) {
        return orderService.listRefunds(orderId(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @PutMapping(path = "/{id}/tracking", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public OrderResponse updateTracking(@PathVariable String id,
            @Valid @RequestBody UpdateTrackingRequest request) {
        return orderService.updateTracking(orderId(id), request.carrier(), request.trackingCode(),
                request.trackingUrl(), request.estimatedDeliveryAt());
    }
    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')")
    @GetMapping(path = "/{id}/tracking-events", produces = MediaType.APPLICATION_JSON_VALUE)
    public java.util.List<java.util.Map<String, Object>> tracking(@PathVariable String id) {
        return orderService.trackingForAdmin(orderId(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','ORDER_MANAGER','SUPPORT')") @PostMapping(path="/{id}/tracking-events",consumes=MediaType.APPLICATION_JSON_VALUE,produces=MediaType.APPLICATION_JSON_VALUE)
    public java.util.Map<String,Object> addTracking(@PathVariable String id,@Valid @RequestBody TrackingEventRequest request){return orderService.addTrackingEvent(orderId(id),request);}

    private static UUID orderId(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException exception) {
            throw new OrderNotFoundException();
        }
    }
}
