# Chatbot Gemini từ Google AI Studio

Backend hỗ trợ Gemini và OpenAI, mặc định chọn Gemini. Khung **Tư vấn** hiện có
được giữ nguyên. Không cần cài dependency mới hoặc migration.

## Tạo khóa và dùng gói miễn phí

1. Mở [API keys trong Google AI Studio](https://aistudio.google.com/apikey), đăng
   nhập Google và chấp nhận điều khoản. Tạo khóa cho project mới hoặc project của
   bạn. Xem [hướng dẫn tạo khóa](https://aistudio.google.com/docs/api-key).
2. Kiểm tra project đang ở **Free tier**. Nếu mục tiêu là dùng miễn phí, dùng một
   project chưa nâng cấp/bật Cloud Billing; không chọn nâng cấp trả phí. Một số
   tài khoản/project có thể cần xác minh để được cấp quota. Khóa API và biến môi
   trường không tự quyết định gói thanh toán của Google.
3. Model mặc định `gemini-3.1-flash-lite` hiện có input/output miễn phí theo
   [bảng giá Google](https://aistudio.google.com/docs/pricing#gemini-3.1-flash-lite).
   Hạn mức không phải vô hạn; xem quota thực tế trong
   [AI Studio Rate limits](https://aistudio.google.com/rate-limit).
4. Mở `.env` ở thư mục `D:/app/srcvscode/LyraShop-backend`, giữ nguyên cấu hình
   database và thêm/sửa các dòng sau (không tạo biến trùng):

```dotenv
AI_CHAT_ENABLED=true
AI_CHAT_PROVIDER=gemini
GEMINI_API_KEY=dan-khoa-google-ai-studio-cua-ban
GEMINI_CHAT_MODEL=gemini-3.1-flash-lite
```

Không cần khóa OpenAI khi dùng Gemini. Không gửi khóa vào chat, Git hoặc `VITE_*`.
Backend không tự chuyển sang nhà cung cấp/mô hình trả phí khi Gemini lỗi hoặc hết
quota. Nếu project Google đã bật billing, việc sử dụng có thể được tính phí theo
gói của project. Xem [billing](https://aistudio.google.com/docs/billing).

## Khởi động và kiểm tra

Dừng backend đang chạy bằng Ctrl+C rồi chạy PowerShell:

```powershell
cd D:\app\srcvscode\LyraShop-backend
.\gradlew.bat bootRun
```

`bootRun` đọc `.env`. Với `java -jar`, xuất biến môi trường vào tiến trình; với
Compose, tạo lại backend sau khi sửa cấu hình. Không thay đổi database hiện có.

Kiểm tra cấu hình đã được server nhận:

```powershell
Invoke-RestMethod http://localhost:8080/api/v1/support-chat/status
```

Kết quả mong đợi là `available: true`, `provider: gemini`. Nếu đổi cổng backend,
thay 8080 tương ứng. Đây chỉ là kiểm tra cấu hình, chưa xác nhận khóa/quota hợp lệ.
Tải lại storefront, mở **Tư vấn**, hỏi "Tôi cần áo đi làm dưới 500 nghìn", rồi hỏi
tiếp "Màu đen size M nhé". Một câu trả lời AI thành công phải không có thông báo
chuyển sang hỗ trợ theo chủ đề.

Nếu `available=false`, kiểm tra `.env`, provider/key và đã restart đúng backend.
Nếu cấu hình đã bật nhưng vẫn dự phòng, kiểm tra khóa đúng project, model có quyền
truy cập và quota trong AI Studio. Google 429 là hết hạn mức hoặc quá nhiều yêu
cầu; quota ngày cần chờ được làm mới, không nhất thiết chỉ một phút. 400/403/404,
lỗi mạng, chặn an toàn hoặc output không hoàn chỉnh được chuyển thành lỗi chung
không lộ khóa. Backend không tự retry để tránh tiêu hao thêm quota.

## Dữ liệu và cách hoạt động

- Gói Gemini miễn phí có thể dùng nội dung để cải thiện sản phẩm; Google yêu cầu
  không gửi thông tin cá nhân/bí mật. Dùng dữ liệu thử cho demo. Xem
  [điều khoản dữ liệu](https://aistudio.google.com/docs/terms#unpaid-services).
- Gemini chỉ có công cụ tìm/đọc sản phẩm đang bán, giá/tồn kho theo biến thể và
  chính sách/liên hệ công khai. Không có công cụ tạo/hủy đơn, thu/hoàn tiền hoặc
  gửi tin cho nhân viên. Phí/giá/tồn kho cuối cùng xác nhận lúc đặt hàng.
- Tra cứu đơn được xử lý trực tiếp trong cửa hàng, không gửi kết quả đơn lên
  Gemini. Frontend loại các tin riêng tư khỏi lịch sử gửi AI; backend cũng chặn
  câu hỏi nhận diện là đơn hàng/email/điện thoại/mã định danh. Đây là bộ lọc giới
  hạn, không thể nhận diện mọi tên/địa chỉ/thông tin cá nhân người dùng tự gõ.
  Vì vậy giao diện nhắc chỉ nhập câu hỏi chung và xem đơn riêng trên web.
- Native `generateContent` được gọi từ server, khóa nằm trong `x-goog-api-key`,
  không nằm trong URL. Tool schemas sử dụng `parametersJsonSchema`. Toàn bộ model
  content/thought signatures được giữ nguyên trong các vòng gọi công cụ của một
  lượt; không đưa suy nghĩ nội bộ lên giao diện. Không tạo phiên/hội thoại lưu trữ
  phía ứng dụng hoặc dùng Grounding/Search trả phí.
- Giới hạn: 500 ký tự/câu, 8 tin lịch sử × 800 ký tự, body 32 KiB; tối đa 3 request
  AI/4 tool calls mỗi lượt, 2.000 output tokens/request. Kết nối 3s/đọc 12s,
  frontend/proxy đợi 60s. Tối đa 3 lượt đồng thời, 10 lượt/phút mỗi tài khoản hoặc
  socket IP, tổng 60 lượt/phút mỗi JVM. Khách sau cùng proxy dùng chung IP quota;
  khi mở rộng nhiều instance cần cơ chế quota dùng chung.
- Search lọc tên/slug và biến thể còn hàng theo giá/màu/size trước khi lấy tối đa
  24 ứng viên, trả tối đa 3 sản phẩm. Không dùng mô tả để quyết định loại hàng.
  Loại/giá khách yêu cầu được kiểm tra lại độc lập với tham số AI; "trên 500 nghìn"
  loại cả mẫu đúng 500.000đ. Không tự đổi loại/nới giá khi không có kết quả.
  Bộ phân tích hỗ trợ các cách ghi tiền thông dụng, chưa phải bộ hiểu mọi câu tự nhiên.
- Tắt AI/thiếu khóa/lỗi/quota: dùng trợ lý theo chủ đề; nguồn dữ liệu cũng lỗi thì
  có nút thử lại. Lịch sử ở RAM trình duyệt, xóa khi đổi tài khoản/hết phiên.

## OpenAI tùy chọn

Nếu chủ dự án muốn dùng OpenAI, đặt `AI_CHAT_PROVIDER=openai`, `OPENAI_API_KEY`
và tùy chọn `OPENAI_CHAT_MODEL=gpt-5.4-mini`. Chỉ nhà cung cấp được chọn mới nhận
request; không có chuyển tự động giữa hai nhà cung cấp.

## Kiểm thử

Backend: `./gradlew.bat test`. Frontend: `npm test`, `npm run build`,
`npm run test:e2e -- --grep "support chat"`. HTTP Gemini/OpenAI được giả lập trong
kiểm thử; bộ trình duyệt tắt cả hai provider, dùng MySQL/backend riêng. Cần một
smoke test nhỏ với khóa thật để xác nhận quyền tài khoản/quota và chất lượng đáp.
