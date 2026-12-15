# Giao thức Client–Server (v1)

Nguồn sự thật là module `auction-contract` (các record, enum, `MessageCodec`). Tài liệu này mô tả
hành vi; khi có mâu thuẫn, sửa cả hai nơi trong cùng một commit.

## 1. Truyền tải

| Mục            | Quy ước                                                                                               |
|----------------|-------------------------------------------------------------------------------------------------------|
| Kênh           | TCP socket, cổng mặc định `8080` (`Protocol.DEFAULT_PORT`)                                            |
| Khung          | Mỗi message là **một dòng** JSON UTF-8 kết thúc bằng `\n` (NDJSON)                                    |
| Kích thước     | Tối đa 64 KB/dòng (`Protocol.MAX_LINE_CHARS`); vượt quá thì server trả `BAD_REQUEST` rồi đóng kết nối |
| Thư viện JSON  | Chỉ dùng `Json.mapper()` (Jackson) ở cả hai phía, không nối chuỗi JSON thủ công                       |
| Mã hóa/giải mã | Chỉ dùng `MessageCodec`                                                                               |
| Tiền           | **Chuỗi** thập phân, vd `"1234.50"` (tránh sai số số thực, dùng `BigDecimal`)                         |
| Thời gian      | ISO-8601 UTC, vd `"2026-01-01T20:00:00Z"`                                                             |
| Giờ chuẩn      | **Server** quyết định mọi mốc thời gian. Client không gửi thời gian đặt giá                           |
| Trường null    | Bị bỏ khỏi JSON; trường lạ bị bỏ qua (cho phép thêm trường mà không vỡ client cũ)                     |
| Treo kết nối   | Client gửi `PING` mỗi ~20 giây; server đóng kết nối nếu im lặng quá 60 giây                           |

Server không bao giờ chờ một client chậm: mỗi kết nối có hàng đợi gửi riêng. Client không đọc kịp, để
dồn quá 10 000 dòng, sẽ bị server ngắt kết nối; client kết nối lại theo mục 7.

## 2. Ba loại dòng

```
Client → Server   Request      {"requestId","type","token","payload"}
Server → Client   Response     {"requestId","success","payload"}  hoặc  {"requestId","success":false,"error","message"}
Server → Client   ServerEvent  {"eventType","payload"}            (server tự đẩy, KHÔNG có requestId)
```

Client phân biệt dòng nhận được: **có `requestId` → Response, có `eventType` → ServerEvent**
(`MessageCodec.decodeServerMessage`).

- `requestId`: chuỗi duy nhất do client sinh (UUID). Server chép nguyên vào Response. Client dùng nó để
  ghép Response với Request (`Map<String, CompletableFuture<Response>>`).
- `token`: lấy từ `LoginResponse`, gửi kèm **mọi** request trừ `REGISTER`, `LOGIN`, `PING`.
- Một kết nối có thể có nhiều request đang chờ. Response **không** đảm bảo theo thứ tự gửi, nên bắt buộc
  ghép theo `requestId`.
- Response và Event có thể xen kẽ nhau trên cùng kết nối. Client phải đọc socket ở một luồng riêng và
  chuyển về luồng JavaFX bằng `Platform.runLater` (`FxThread`).

### Request không hợp lệ

Server đọc `requestId` trước, rồi mới kiểm tra `type`. Nên dù `type` sai hay payload hỏng, client vẫn
nhận được Response `BAD_REQUEST` đúng `requestId` của mình. Nếu cả `requestId` cũng không đọc được
(JSON hỏng), Response có `requestId` bị bỏ trống.

## 3. Xác thực và phân quyền

- Đăng nhập thành công trả `token`. Server lưu token trong `TokenService` và gắn `User` vào phiên
  kết nối. Thiếu hoặc sai token → `UNAUTHENTICATED`.
- `REGISTER` chỉ cho vai trò `BIDDER` hoặc `SELLER`. Đăng ký `ADMIN` bị từ chối `FORBIDDEN`.
- Tài khoản bị khóa (`BlockListRepository`) đăng nhập bị `FORBIDDEN`; token đang dùng bị vô hiệu.
- Server **luôn** kiểm tra vai trò và quyền sở hữu ở tầng application (`Permissions`); handler không tin
  bất kỳ `bidderId`/`sellerId` nào client gửi. `bidderId` luôn lấy từ token.

## 4. Bảng lệnh

"Đăng nhập" = cần `token`. Kiểu lấy từ các package `request`, `response`, `dto` của `auction-contract`.

| Lệnh              | Ai được gọi                 | Payload gửi                      | Payload trả về                   | Ghi chú                                                                                                                                                                                                                                              |
|-------------------|-----------------------------|----------------------------------|----------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `REGISTER`        | Công khai                   | `RegisterRequest`                | `UserDto`                        | Trùng username → `CONFLICT`                                                                                                                                                                                                                          |
| `LOGIN`           | Công khai                   | `LoginRequest`                   | `LoginResponse`                  | Sai tài khoản/mật khẩu → `UNAUTHENTICATED`                                                                                                                                                                                                           |
| `LOGOUT`          | Đăng nhập                   | –                                | –                                | Hủy token, hủy mọi subscription của kết nối                                                                                                                                                                                                          |
| `SWITCH_ROLE`     | Đăng nhập                   | `SwitchRoleRequest`              | `UserDto`                        | Chuyển chế độ mua (`BIDDER`) / bán (`SELLER`), token giữ nguyên. Chuyển sang bán thì tắt mọi auto-bid của tài khoản. Admin → `FORBIDDEN`; role khác → `VALIDATION`                                                                                                                                       |
| `PING`            | Công khai                   | –                                | `PongResponse`                   | Giữ kết nối; có giờ server                                                                                                                                                                                                                           |
| `LIST_AUCTIONS`   | Đăng nhập                   | `ListAuctionsRequest` (tùy chọn) | `AuctionListResponse`            | Lọc theo `status`, `mine`                                                                                                                                                                                                                            |
| `GET_AUCTION`     | Đăng nhập                   | `AuctionIdRequest`               | `AuctionDto`                     |                                                                                                                                                                                                                                                      |
| `GET_BID_HISTORY` | Đăng nhập                   | `AuctionIdRequest`               | `BidHistoryResponse`             | Tăng dần theo thời gian, dùng cho line chart                                                                                                                                                                                                         |
| `PLACE_BID`       | BIDDER                      | `PlaceBidRequest`                | `BidDto`                         | Xem mục 6                                                                                                                                                                                                                                            |
| `SET_AUTO_BID`    | BIDDER                      | `SetAutoBidRequest`              | `AutoBidDto`                     | Có thể sinh thêm `BID_PLACED` ngay lập tức                                                                                                                                                                                                           |
| `REMOVE_AUTO_BID` | BIDDER                      | `AuctionIdRequest`               | –                                |                                                                                                                                                                                                                                                      |
| `SUBSCRIBE`       | Đăng nhập                   | `SubscribeRequest`               | `AuctionDto` (ảnh chụp hiện tại) | Sau đó nhận event của phiên này                                                                                                                                                                                                                      |
| `UNSUBSCRIBE`     | Đăng nhập                   | `SubscribeRequest`               | –                                | Idempotent                                                                                                                                                                                                                                           |
| `LIST_MY_ITEMS`   | SELLER                      | –                                | `ItemListResponse`               |                                                                                                                                                                                                                                                      |
| `CREATE_ITEM`     | SELLER                      | `ItemRequest` (`itemId` = null)  | `ItemDto`                        | `attributes` phụ thuộc `type` (mục 8)                                                                                                                                                                                                                |
| `UPDATE_ITEM`     | SELLER sở hữu               | `ItemRequest` (có `itemId`)      | `ItemDto`                        | Item đang trong phiên OPEN/RUNNING → `CONFLICT`                                                                                                                                                                                                      |
| `DELETE_ITEM`     | SELLER sở hữu               | `ItemIdRequest`                  | –                                | Item đã gắn với bất kỳ phiên nào (kể cả đã kết thúc) → `CONFLICT`                                                                                                                                                                                    |
| `CREATE_AUCTION`  | SELLER sở hữu item          | `CreateAuctionRequest`           | `AuctionDto`                     | Giá khởi điểm lấy từ item. Hai trường sniping cùng null = tắt anti-sniping. `endTime` đã qua → `VALIDATION`. Item đang có phiên OPEN/RUNNING hoặc phiên đã có người thắng → `CONFLICT` (phiên bị hủy, hoặc kết thúc không ai bid, thì đăng lại được) |
| `CANCEL_AUCTION`  | SELLER sở hữu hoặc ADMIN    | `AuctionIdRequest`               | `AuctionDto`                     | Phiên PAID/CANCELED → `INVALID_STATE`. SELLER chỉ hủy được khi chưa có bid (có bid → `INVALID_STATE`); ADMIN hủy được cả phiên đã có bid                                                                                                             |
| `PAY_AUCTION`     | Người thắng cuộc hoặc ADMIN | `AuctionIdRequest`               | `AuctionDto` (`PAID`)            | Chỉ khi `FINISHED` và có người thắng                                                                                                                                                                                                                 |
| `LIST_USERS`      | ADMIN                       | –                                | `UserListResponse`               |                                                                                                                                                                                                                                                      |
| `BLOCK_USER`      | ADMIN                       | `UserIdRequest`                  | –                                | Khóa tài khoản: token đang dùng bị hủy ở request kế tiếp, đăng nhập lại → `FORBIDDEN`. Tự khóa chính mình → `VALIDATION`                                                                                                                             |
| `UNBLOCK_USER`    | ADMIN                       | `UserIdRequest`                  | –                                | Mở khóa tài khoản                                                                                                                                                                                                                                    |

Payload là object JSON; lệnh không có payload thì bỏ trường `payload` hoặc để `null`.

`AuctionDto.sellerName`, `AuctionDto.leaderName`, `BidDto.bidderName` và
`AuctionFinishedPayload.winnerName` là tên đăng nhập, **chỉ để hiển thị**; so sánh danh tính luôn dùng id.
`UserDto.blocked` chỉ có ý nghĩa trong kết quả `LIST_USERS`. Tiền có tối đa 2 chữ số thập phân và 17 chữ số
phần nguyên, sai → `VALIDATION`.

## 5. Event server đẩy

Chỉ gửi tới kết nối **đã `SUBSCRIBE`** phiên đó. Mọi payload có `auctionId` và `occurredAt` (giờ server).

| `eventType`        | Payload                   | Khi nào                                                                                                                                                                                                                                                                                                                |
|--------------------|---------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `AUCTION_STARTED`  | `AuctionLifecyclePayload` | OPEN → RUNNING                                                                                                                                                                                                                                                                                                         |
| `BID_PLACED`       | `BidPlacedPayload`        | Mỗi bid hợp lệ, **kể cả bid do auto-bid sinh ra** (mỗi bid một event). Một lần resolve auto-bid ghi tối đa 50 bid từng bước; nếu cuộc đấu vẫn chưa xong thì phần còn lại gộp thành **một** bid cuối của người thắng (giá cuối vẫn đúng như đặt từng bước). Nên giá giữa hai event liên tiếp có thể nhảy nhiều bước giá |
| `AUCTION_EXTENDED` | `AuctionExtendedPayload`  | Anti-sniping kéo dài phiên                                                                                                                                                                                                                                                                                             |
| `AUCTION_FINISHED` | `AuctionFinishedPayload`  | RUNNING → FINISHED; `winnerId` null nếu không có bid                                                                                                                                                                                                                                                                   |
| `AUCTION_CANCELED` | `AuctionLifecyclePayload` | Phiên bị hủy                                                                                                                                                                                                                                                                                                           |

`BID_PLACED.endTime` là giờ kết thúc **sau** bid đó (đã gồm anti-sniping), nên client cập nhật đồng hồ
đếm ngược từ chính event này. Khi anti-sniping kích hoạt, server phát `BID_PLACED` rồi `AUCTION_EXTENDED`.

## 6. Đặt giá và xử lý lỗi

`PLACE_BID` trả `BidDto` khi bid được ghi nhận. Mọi bid bị từ chối trả Response `success=false`:

| `error`           | Ý nghĩa                                                                                 | Nguồn trong code                                   |
|-------------------|-----------------------------------------------------------------------------------------|----------------------------------------------------|
| `BAD_REQUEST`     | JSON hỏng, thiếu trường, type lạ, dòng quá dài                                          | `ProtocolException`                                |
| `VALIDATION`      | Dữ liệu sai (giá âm, `endTime` trước `startTime`...)                                    | `ValidationException`                              |
| `INVALID_BID`     | Giá không cao hơn giá hiện tại, Seller tự đấu giá                                       | `InvalidBidException`                              |
| `AUCTION_CLOSED`  | Phiên không ở RUNNING hoặc ngoài khung giờ                                              | `AuctionClosedException`                           |
| `INVALID_STATE`   | Chuyển trạng thái không hợp lệ                                                          | `IllegalStateTransitionException`                  |
| `UNAUTHENTICATED` | Thiếu/sai token, sai mật khẩu                                                           | `AuthenticationException`, `UnauthorizedException` |
| `FORBIDDEN`       | Sai vai trò hoặc không sở hữu tài nguyên                                                | `ForbiddenException`                               |
| `NOT_FOUND`       | Không có auction/item/user                                                              | `NotFoundException`                                |
| `CONFLICT`        | Trùng username; item đang bận (đang có phiên nên không sửa, xóa, hay mở phiên mới được) | `ConflictException`, `DuplicateUserException`      | `ConflictException`, `DuplicateUserException`      |
| `INTERNAL`        | Lỗi server/DB. `message` **không** lộ chi tiết; chi tiết chỉ ghi log server             | mọi exception khác                                 |

Bid thua do cạnh tranh (hai người đặt cùng lúc) cũng là `INVALID_BID`: server xử lý tuần tự theo từng
phiên, người đến sau thấy giá đã tăng. Client nên hiển thị thông báo rồi cập nhật giá hiện tại.

## 7. Đồng bộ thời gian thực (cách client không bị lệch hoặc mất dữ liệu)

Mở màn hình đấu giá trực tiếp theo đúng thứ tự:

```
1. SUBSCRIBE(auctionId)       → AuctionDto        (bắt đầu nhận event ngay từ lúc này)
2. GET_BID_HISTORY(auctionId) → BidHistoryResponse (vẽ line chart ban đầu)
3. Mỗi BID_PLACED nhận được   → thêm vào chart, cập nhật giá, người dẫn đầu, đồng hồ
```

Subscribe **trước**, lấy lịch sử **sau**, nên không mất bid nào xảy ra giữa hai bước. Cái giá phải trả là
một bid có thể xuất hiện ở cả lịch sử lẫn event, nên client **phải loại trùng theo `bid.id`**.

Event có thể đến không đúng thứ tự khi nhiều bid đồng thời, vì server publish sau khi nhả khóa phiên.
Quy tắc phía client:
- Sắp xếp điểm trên chart theo `bid.placedAt`.
- Chỉ cập nhật "giá hiện tại" và "người dẫn đầu" khi `bid.amount` lớn hơn giá đang hiển thị
  (giá chỉ tăng, nên event cũ đến muộn không được kéo giá xuống).
- Chỉ cập nhật `endTime` khi lớn hơn `endTime` đang có (anti-sniping chỉ kéo dài).

Đồng hồ đếm ngược: client gửi `PING`, tính độ lệch `offset = serverTime - giờ máy` rồi hiển thị
`endTime - (giờ máy + offset)`. Server vẫn là bên duy nhất quyết định phiên đóng.

Mất kết nối: client tự kết nối lại (sau 1, 2, 3... rồi mỗi 5 giây). Token cũ còn hiệu lực thì làm lại 3
bước trên cho phiên đang xem; server đã khởi động lại (`UNAUTHENTICATED`) thì về màn đăng nhập. Subscription không được lưu qua kết nối.

## 8. Thuộc tính `attributes` của Item

| `type`        | Khóa bắt buộc                      | Kiểu                    |
|---------------|------------------------------------|-------------------------|
| `ELECTRONICS` | `brand`, `warrantyMonths`          | chuỗi, số nguyên        |
| `ART`         | `artist`, `creationYear`           | chuỗi, số nguyên        |
| `VEHICLE`     | `make`, `model`, `manufactureYear` | chuỗi, chuỗi, số nguyên |

Thiếu khóa hoặc sai kiểu → `VALIDATION` (do `ItemFactory`).

## 9. Ví dụ

Đăng nhập:
```json
→ {"requestId":"1","type":"LOGIN","payload":{"username":"an","password":"secret"}}
← {"requestId":"1","success":true,"payload":{"token":"7f3c...","user":{"id":"u1","username":"an","role":"BIDDER"}}}
```

Đặt giá thành công, rồi mọi client đang subscribe nhận event:
```json
→ {"requestId":"2","type":"PLACE_BID","token":"7f3c...","payload":{"auctionId":"a1","amount":"150.00"}}
← {"requestId":"2","success":true,"payload":{"id":"b9","auctionId":"a1","bidderId":"u1","amount":"150.00","placedAt":"2026-01-01T19:59:50Z","bidderName":"lan"}}
← {"eventType":"BID_PLACED","payload":{"auctionId":"a1","bid":{"id":"b9","auctionId":"a1","bidderId":"u1","amount":"150.00","placedAt":"2026-01-01T19:59:50Z","bidderName":"lan"},"currentPrice":"150.00","leaderId":"u1","endTime":"2026-01-01T20:01:00Z","occurredAt":"2026-01-01T19:59:50Z"}}
← {"eventType":"AUCTION_EXTENDED","payload":{"auctionId":"a1","previousEndTime":"2026-01-01T20:00:00Z","newEndTime":"2026-01-01T20:01:00Z","occurredAt":"2026-01-01T19:59:50Z"}}
```

Đặt giá thấp:
```json
→ {"requestId":"3","type":"PLACE_BID","token":"7f3c...","payload":{"auctionId":"a1","amount":"100.00"}}
← {"requestId":"3","success":false,"error":"INVALID_BID","message":"Bid must be higher than the current price 150.00"}
```

## 10. Thay đổi giao thức

- Thêm trường mới vào payload hoặc thêm `MessageType`/`EventType`/`ErrorCode`: **tương thích ngược**
  (client cũ bỏ qua trường lạ), không cần đổi `Protocol.VERSION`.
- Đổi tên/xóa/đổi nghĩa trường, hoặc đổi quy ước ở mục 1–2: tăng `Protocol.VERSION`.
- Mỗi thay đổi phải cập nhật tài liệu này và test trong `auction-contract` trong cùng commit.
