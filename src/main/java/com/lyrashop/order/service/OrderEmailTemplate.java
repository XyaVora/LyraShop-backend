package com.lyrashop.order.service;

import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.PaymentStatus;
import com.lyrashop.order.entity.ShopOrder;

public final class OrderEmailTemplate {
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", VIETNAMESE)
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final Map<String, String> TITLES = Map.ofEntries(
            Map.entry("ORDER_PLACED", "Đã tiếp nhận đơn hàng"),
            Map.entry("CONFIRMED", "Đơn hàng đã được xác nhận"),
            Map.entry("PROCESSING", "Đơn hàng đang được chuẩn bị"),
            Map.entry("SHIPPING", "Đơn hàng đang được giao"),
            Map.entry("DELIVERED", "Đơn hàng đã giao thành công"),
            Map.entry("CANCELLED", "Đơn hàng đã được hủy"),
            Map.entry("EXPIRED", "Đơn hàng đã hết hạn chờ xác nhận hoặc thanh toán"),
            Map.entry("PAYMENT_CONFIRMED", "Đã nhận thanh toán SePay"),
            Map.entry("TRACKING_ASSIGNED", "Đã cập nhật vận đơn"),
            Map.entry("DELIVERY_FAILED", "Giao hàng chưa thành công"),
            Map.entry("DELIVERY_RETRY", "Đơn hàng sẽ được giao lại"),
            Map.entry("RETURNING_TO_SHOP", "Hàng đang hoàn về shop"),
            Map.entry("RETURNED_TO_SHOP", "Shop đã nhận lại hàng hoàn"),
            Map.entry("RETURN_REQUESTED", "Đã tiếp nhận yêu cầu trả hàng"),
            Map.entry("RETURN_CANCELLED", "Yêu cầu trả hàng đã được hủy"),
            Map.entry("RETURN_APPROVED", "Yêu cầu trả hàng đã được duyệt"),
            Map.entry("RETURN_REJECTED", "Yêu cầu trả hàng chưa được chấp nhận"),
            Map.entry("RETURN_RECEIVED", "Shop đã nhận hàng trả lại"),
            Map.entry("REFUNDED", "Đã ghi nhận khoản hoàn tiền"),
            Map.entry("PARTIALLY_REFUNDED", "Đã ghi nhận khoản hoàn tiền")
    );

    private OrderEmailTemplate() {}

    public static boolean supports(String event) { return TITLES.containsKey(event); }

    public static Message render(ShopOrder order, String customerName, String event, String description, String baseUrl) {
        String title = TITLES.get(event);
        if (title == null) throw new IllegalArgumentException("unsupported order notification event");
        String payment = switch (order.getPaymentStatus()) {
            case UNPAID -> "Chưa thanh toán";
            case PAID -> "Đã thanh toán";
            case REFUNDED -> "Đã ghi nhận hoàn tiền";
            case FAILED -> "Thanh toán chưa thành công";
        };
        StringBuilder body = new StringBuilder("Chào ")
                .append(customerName == null || customerName.isBlank() ? "bạn" : customerName.strip())
                .append(",\n\n").append(title).append(".\n")
                .append("Mã đơn hàng: ").append(order.getId()).append("\n")
                .append(description).append("\n\n")
                .append("Giá trị đơn: ").append(money(order.getTotalAmount())).append("\n")
                .append("Thanh toán: ").append(order.getPaymentMethod() == PaymentMethod.COD ? "Thu hộ COD" : "SePay QR")
                .append(" · ").append(payment).append("\n");
        if (order.getRefundedAmount().signum() > 0) {
            body.append("Tổng tiền hoàn đã ghi nhận: ").append(money(order.getRefundedAmount())).append("\n");
        }
        if ("ORDER_PLACED".equals(event) && order.getPaymentMethod() == PaymentMethod.SEPAY
                && order.getPaymentStatus() == PaymentStatus.UNPAID && order.getExpiresAt() != null) {
            body.append("Hạn thanh toán: ").append(TIME.format(order.getExpiresAt())).append(" (giờ Việt Nam).\n")
                    .append("Mở chi tiết đơn để xem mã QR. Chỉ chuyển khoản trước hạn thanh toán.\n");
        }
        if (order.getPaymentStatus() == PaymentStatus.PAID
                && ("CANCELLED".equals(event) || "RETURNED_TO_SHOP".equals(event))) {
            body.append("Đơn đã thanh toán; cửa hàng sẽ kiểm tra và xử lý khoản hoàn riêng. ")
                    .append("Thông báo này không có nghĩa là tiền đã được hoàn.\n");
        }
        body.append("\nXem chi tiết đơn hàng: ").append(baseUrl).append("/orders/").append(order.getId())
                .append("\nBạn cần đăng nhập tài khoản đã đặt đơn để xem thông tin.\n\nCảm ơn bạn đã mua sắm tại LYRA.");
        return new Message("LYRA · Đơn #" + order.getId().toString().substring(0, 8).toUpperCase(Locale.ROOT)
                + " · " + title, body.toString());
    }

    private static String money(java.math.BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(VIETNAMESE);
        format.setMaximumFractionDigits(2);
        return format.format(amount) + " VND";
    }

    public record Message(String subject, String body) {}
}
