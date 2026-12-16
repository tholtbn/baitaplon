# Hệ thống đấu giá trực tuyến

Bài tập lớn Lập trình nâng cao: hệ thống đấu giá Client–Server bằng Java 21, JavaFX, giao tiếp qua
Socket (mỗi dòng một JSON) và lưu dữ liệu bằng H2.

## Cấu trúc module

| Module | Vai trò |
|---|---|
| `auction-contract` | Giao thức dùng chung client–server: `Request`, `Response`, `ServerEvent`, DTO, `MessageCodec` (xem `docs/protocol.md`) |
| `auction-domain` | Mô hình nghiệp vụ: `Entity` → `User` (Bidder/Seller/Admin), `Item` (Electronics/Art/Vehicle), `Auction`, `BidTransaction`, auto-bid, anti-sniping |
| `auction-application` | Service nghiệp vụ, khóa theo phiên (chống lost update), event bus (Observer), scheduler đóng/mở phiên, interface repository |
| `auction-infrastructure` | Cài đặt repository bằng JDBC/H2 (DAO), BCrypt, token, dữ liệu demo |
| `auction-server` | Socket server: `ClientSession` → `CommandDispatcher` → handler → service; `EventBroadcaster` đẩy event realtime |
| `auction-client` | Giao diện JavaFX (MVC + FXML) |

Chỉ server truy cập database. Client chỉ phụ thuộc `auction-contract`.

## Chạy hệ thống

Yêu cầu: JDK 21 trở lên, Maven 3.9 trở lên.

```bash
# 1. Build và chạy toàn bộ test
mvn clean verify

# 2. Cài các module vào kho Maven cục bộ (một lần sau mỗi lần sửa code)
mvn install -DskipTests

# 3. Chạy server (cổng 8080; database lưu ở ~/.auction-system/auctiondb)
mvn -pl auction-server exec:java

# 4. Mở client (mỗi lệnh một cửa sổ; mở 2 cửa sổ để thấy cập nhật realtime)
mvn -pl auction-client javafx:run
```

Lần chạy đầu, server tự nạp dữ liệu demo. Tài khoản `admin` luôn được đảm bảo tồn tại, kể cả với
database cũ:

| Tài khoản | Mật khẩu | Vai trò |
|---|---|---|
| `admin` | `admin123` | ADMIN |
| `seller1` | `123456` | SELLER |
| `bidder1`, `bidder2` | `123456` | BIDDER |

Có 3 phiên demo: một phiên đang chạy 30 phút, một phiên kết thúc sau 3 phút (để xem phiên tự đóng
và xác định người thắng), một phiên bắt đầu sau 2 phút. Cả ba bật anti-sniping: bid trong 30 giây
cuối thì phiên được gia hạn thêm 60 giây.

Tùy chọn khi chạy server:

- Cổng khác: `mvn -pl auction-server exec:java -Dexec.args="9090"`
- Database khác: thêm `-Dauction.db.url=jdbc:h2:file:/duong/dan/khac`
- Database nằm trong thư mục người dùng (Windows: `C:\Users\<tên>\.auction-system`), nên chạy server từ
  IntelliJ hay từ lệnh `mvn` ở thư mục nào cũng dùng chung dữ liệu. Server in đường dẫn này khi khởi động.
- Xóa sạch dữ liệu: dừng server rồi xóa thư mục `.auction-system` ở trên

## Tài khoản và chế độ Mua/Bán

- Đăng ký chỉ cần tên đăng nhập, email đúng định dạng (`ten@gmail.com`, `ten@congty.com.vn`) và mật
  khẩu 6–64 ký tự không dấu. Ô mật khẩu cảnh báo ngay nếu đang bật bộ gõ tiếng Việt (Telex/VNI).
- Một tài khoản dùng được cả để mua và để bán: nút **Chuyển sang Bán hàng** / **Chuyển sang Đấu giá** ở
  thanh trên cùng (lệnh `SWITCH_ROLE`). Người bán không đặt giá được phiên của chính mình. Auto-Bid đã bật vẫn tiếp tục chạy khi chuyển sang bán.
- Tài khoản quản trị không tự đăng ký được; dùng `admin / admin123`.

## Kết thúc phiên, quản trị và mất kết nối

- Phiên FINISHED có người thắng: người thắng (hoặc admin) mở lại phiên và bấm **Xác nhận thanh toán** để
  chuyển sang PAID.
- Admin khóa/mở khóa tài khoản ở tab **Danh Sách Người Dùng**.
- Mất kết nối: client hiện thanh đỏ và tự kết nối lại. Nếu server đã khởi động lại thì phải đăng nhập lại.

## Kiểm thử

`mvn verify` chạy unit test của từng module, test repository trên H2 trong bộ nhớ và test tích hợp
`ServerIntegrationTest`. Test tích hợp khởi động server thật và đóng vai nhiều client qua socket:
đăng ký, đăng nhập, đặt giá, nhận event realtime, anti-sniping, auto-bid, đóng phiên, nhiều người
đặt giá đồng thời. GitHub Actions chạy lệnh này mỗi lần push.

## Design pattern

| Pattern | Ở đâu |
|---|---|
| Singleton | `AppConfig`, `DataSourceProvider` (server), `ServerConnection` (client) |
| Factory Method | `ItemCreator.newItem`, lớp con `ElectronicsCreator`/`ArtCreator`/`VehicleCreator`; `ItemFactory` chọn creator theo loại |
| Observer | `InMemoryEventBus` + `EventBroadcaster` đẩy event qua socket |
| Command | `CommandHandler` theo từng `MessageType` trong `CommandDispatcher` |
