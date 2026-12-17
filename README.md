# Hệ thống đấu giá trực tuyến

Bài tập lớn Lập trình nâng cao: hệ thống đấu giá Client–Server bằng Java 21, JavaFX, giao tiếp qua
Socket (mỗi dòng một JSON) và lưu dữ liệu bằng H2.

## Mô tả bài toán và phạm vi

Hệ thống cho phép nhiều người dùng tham gia đấu giá trực tuyến cùng lúc. Người bán đăng sản phẩm và
mở phiên; người mua đặt giá và thấy giá thay đổi theo thời gian thực; hệ thống tự đóng phiên và xác
định người thắng. Bài toán trọng tâm là xử lý đúng khi nhiều người đặt giá đồng thời.

- **Đối tượng sử dụng:** người mua (Bidder), người bán (Seller), quản trị viên (Admin).
- **Trong phạm vi:** ứng dụng desktop theo mô hình Client–Server, chạy trên một máy hoặc mạng LAN.
- **Ngoài phạm vi:** thanh toán qua ngân hàng/ví điện tử (chỉ xác nhận trạng thái PAID), giao hàng,
  phiên bản web và mobile.

## Công nghệ sử dụng

| Thành phần | Công nghệ |
|---|---|
| Ngôn ngữ, build | Java 21, Maven (multi-module) |
| Giao diện | JavaFX 21, FXML, CSS |
| Giao tiếp | TCP Socket, JSON (Jackson) |
| Cơ sở dữ liệu | H2 (nhúng, không cần cài riêng), JDBC |
| Bảo mật | BCrypt để băm mật khẩu |
| Kiểm thử, CI | JUnit 5, ArchUnit, GitHub Actions |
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
## Chức năng đã hoàn thành

**Tài khoản**
- [x] Đăng ký, đăng nhập, đăng xuất
- [x] Chuyển đổi giữa chế độ mua và bán

**Người bán**
- [x] Thêm, sửa, xóa sản phẩm (đồ điện tử, tác phẩm nghệ thuật, xe)
- [x] Tạo và hủy phiên đấu giá

**Người mua**
- [x] Xem, lọc danh sách phiên theo trạng thái
- [x] Đặt giá thủ công và tự động (Auto-Bid)
- [x] Xem lịch sử đặt giá và biểu đồ giá theo thời gian thực
- [x] Xác nhận thanh toán khi thắng phiên

**Quản trị viên**
- [x] Xem danh sách, khóa/mở khóa tài khoản
- [x] Giám sát và hủy phiên đấu giá

**Hệ thống**
- [x] Tự động mở/đóng phiên, xác định người thắng
- [x] Anti-sniping: gia hạn khi có người đặt giá ở những giây cuối
- [x] Xử lý nhiều người đặt giá đồng thời
- [x] Client tự kết nối lại khi mất mạng

## Video demo

https://drive.google.com/file/d/1sulnVSDh95u-47emhcOy9h5Au9H1KQcP/view?usp=sharing

## Design pattern

| Pattern | Ở đâu |
|---|---|
| Singleton | `AppConfig`, `DataSourceProvider` (server), `ServerConnection` (client) |
| Factory Method | `ItemCreator.newItem`, lớp con `ElectronicsCreator`/`ArtCreator`/`VehicleCreator`; `ItemFactory` chọn creator theo loại |
| Observer | `InMemoryEventBus` + `EventBroadcaster` đẩy event qua socket |
| Command | `CommandHandler` theo từng `MessageType` trong `CommandDispatcher` |
