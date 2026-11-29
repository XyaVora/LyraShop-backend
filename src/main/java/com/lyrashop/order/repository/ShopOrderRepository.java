package com.lyrashop.order.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.lyrashop.dashboard.repository.BestSellerProjection;
import com.lyrashop.dashboard.repository.OrderStatusCount;
import com.lyrashop.order.entity.ShopOrder;

public interface ShopOrderRepository extends JpaRepository<ShopOrder, UUID>, JpaSpecificationExecutor<ShopOrder> {

    List<ShopOrder> findAllByUserIdOrderByCreatedAtDescIdDesc(UUID userId);

    List<ShopOrder> findAllByOrderByCreatedAtDescIdDesc();

    @Query("""
            select shopOrder from ShopOrder shopOrder
            where shopOrder.returnStatus = 'REQUESTED'
               or shopOrder.status in (
                    com.lyrashop.order.entity.OrderStatus.PENDING,
                    com.lyrashop.order.entity.OrderStatus.CONFIRMED,
                    com.lyrashop.order.entity.OrderStatus.PROCESSING,
                    com.lyrashop.order.entity.OrderStatus.DELIVERY_FAILED,
                    com.lyrashop.order.entity.OrderStatus.RETURNING_TO_SHOP)
               or (shopOrder.status = com.lyrashop.order.entity.OrderStatus.RETURNED_TO_SHOP
                   and shopOrder.paymentStatus = com.lyrashop.order.entity.PaymentStatus.PAID)
            order by shopOrder.updatedAt desc, shopOrder.id desc
            """)
    List<ShopOrder> findActionableForAdmin(Pageable pageable);

    @Query("""
            select shopOrder from ShopOrder shopOrder
            where lower(shopOrder.shippingPhone) like lower(concat('%', :query, '%'))
               or lower(coalesce(shopOrder.trackingCode, '')) like lower(concat('%', :query, '%'))
            order by shopOrder.createdAt desc, shopOrder.id desc
            """)
    List<ShopOrder> searchForAdmin(@Param("query") String query, Pageable pageable);

    Optional<ShopOrder> findByIdAndUserId(UUID id, UUID userId);

    Optional<ShopOrder> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

    @Query("""
            select o.id from ShopOrder o
            where o.status = com.lyrashop.order.entity.OrderStatus.PENDING
              and o.paymentStatus = com.lyrashop.order.entity.PaymentStatus.UNPAID
              and o.expiresAt <= :now
            order by o.expiresAt, o.id
            """)
    List<UUID> findExpiredPendingIds(@Param("now") java.time.Instant now, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select shopOrder from ShopOrder shopOrder where shopOrder.id = :id")
    Optional<ShopOrder> findForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select shopOrder from ShopOrder shopOrder where shopOrder.id = :id and shopOrder.userId = :userId")
    Optional<ShopOrder> findForUpdateByUser(@Param("id") UUID id, @Param("userId") UUID userId);

    @Query("""
            select count(item) > 0
            from ShopOrder shopOrder
            join shopOrder.items item
            where shopOrder.userId = :userId
              and shopOrder.status = com.lyrashop.order.entity.OrderStatus.DELIVERED
              and item.productId = :productId
            """)
    boolean hasDeliveredProduct(@Param("userId") UUID userId, @Param("productId") UUID productId);

    @Query("""
            select coalesce(sum(shopOrder.totalAmount - shopOrder.refundedAmount), 0)
            from ShopOrder shopOrder
            where shopOrder.paymentStatus = com.lyrashop.order.entity.PaymentStatus.PAID
              and shopOrder.status not in (com.lyrashop.order.entity.OrderStatus.CANCELLED,
                  com.lyrashop.order.entity.OrderStatus.RETURNED_TO_SHOP)
            """)
    BigDecimal sumPaidTotal();
    @Query("select coalesce(sum(o.totalAmount - o.refundedAmount),0) from ShopOrder o where o.userId=:userId and o.paymentStatus=com.lyrashop.order.entity.PaymentStatus.PAID and o.status not in (com.lyrashop.order.entity.OrderStatus.CANCELLED, com.lyrashop.order.entity.OrderStatus.RETURNED_TO_SHOP)")
    BigDecimal sumPaidTotalByUserId(@Param("userId") UUID userId);

    @Query("""
            select count(shopOrder)
            from ShopOrder shopOrder
            where shopOrder.paymentStatus = com.lyrashop.order.entity.PaymentStatus.PAID
              and shopOrder.status not in (com.lyrashop.order.entity.OrderStatus.CANCELLED,
                  com.lyrashop.order.entity.OrderStatus.RETURNED_TO_SHOP)
            """)
    long countPaid();

    @Query("""
            select shopOrder.status as status, count(shopOrder) as total
            from ShopOrder shopOrder
            group by shopOrder.status
            """)
    List<OrderStatusCount> countGroupedByStatus();

    @Query("""
            select item.productId as productId,
                   min(item.productName) as productName,
                   coalesce(sum(item.quantity), 0) as quantitySold,
                   coalesce(sum(item.subtotal), 0) as revenue
            from ShopOrder shopOrder
            join shopOrder.items item
            where shopOrder.paymentStatus = com.lyrashop.order.entity.PaymentStatus.PAID
              and shopOrder.status not in (com.lyrashop.order.entity.OrderStatus.CANCELLED,
                  com.lyrashop.order.entity.OrderStatus.RETURNED_TO_SHOP)
            group by item.productId
            order by sum(item.quantity) desc, sum(item.subtotal) desc, item.productId asc
            """)
    List<BestSellerProjection> findBestSellers(Pageable pageable);
}
