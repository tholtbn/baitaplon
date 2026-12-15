package com.auction.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.AutoBidDto;
import com.auction.contract.dto.BidDto;
import com.auction.contract.dto.ItemDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.event.AuctionExtendedPayload;
import com.auction.contract.event.AuctionFinishedPayload;
import com.auction.contract.event.BidPlacedPayload;
import com.auction.contract.protocol.EventType;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Response;
import com.auction.contract.protocol.ServerEvent;
import com.auction.contract.request.AuctionIdRequest;
import com.auction.contract.request.CreateAuctionRequest;
import com.auction.contract.request.ItemRequest;
import com.auction.contract.request.ListAuctionsRequest;
import com.auction.contract.request.LoginRequest;
import com.auction.contract.request.PlaceBidRequest;
import com.auction.contract.request.RegisterRequest;
import com.auction.contract.request.SetAutoBidRequest;
import com.auction.contract.request.SubscribeRequest;
import com.auction.contract.request.UserIdRequest;
import com.auction.contract.response.AuctionListResponse;
import com.auction.contract.response.BidHistoryResponse;
import com.auction.contract.response.ItemListResponse;
import com.auction.contract.response.LoginResponse;
import com.auction.contract.response.UserListResponse;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.ErrorCode;
import com.auction.contract.vocab.ItemType;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.user.Admin;
import com.auction.server.support.TestClient;
import com.auction.server.support.TestServer;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Chạy server thật và nói chuyện qua socket đúng như client JavaFX. */
class ServerIntegrationTest {

    private TestServer server;
    private final List<TestClient> clients = new ArrayList<>();

    @BeforeEach
    void startServer() throws Exception {
        server = new TestServer();
    }

    @AfterEach
    void stopServer() throws Exception {
        for (TestClient client : clients) {
            client.close();
        }
        server.close();
    }

    // ---------- tiện ích ----------

    private TestClient connect() throws Exception {
        TestClient client = server.connect();
        clients.add(client);
        return client;
    }

    private static Response ok(Response response) {
        assertTrue(
            response.success(),
            () -> "expected success but got " + response.error() + ": " + response.message()
        );
        return response;
    }

    private static void assertError(ErrorCode expected, Response response) {
        assertFalse(response.success(), "expected error " + expected);
        assertEquals(expected, response.error(), response.message());
    }

    /** Đăng ký + đăng nhập, trả về client đã gắn token. */
    private TestClient userClient(String username, Role role) throws Exception {
        TestClient client = connect();
        ok(
            client.call(
                MessageType.REGISTER,
                new RegisterRequest(username, "secret", username + "@x.com", role)
            )
        );
        LoginResponse login = ok(
            client.call(MessageType.LOGIN, new LoginRequest(username, "secret"))
        ).payloadAs(LoginResponse.class);
        client.setToken(login.token());
        return client;
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    /** Seller tạo sản phẩm + phiên 10 phút (anti-sniping 30s/60s), rồi scheduler mở phiên. */
    private AuctionDto runningAuction(TestClient seller) throws Exception {
        ItemDto item = ok(
            seller.call(
                MessageType.CREATE_ITEM,
                new ItemRequest(
                    null,
                    ItemType.ELECTRONICS,
                    "Phone",
                    "Like new",
                    money("100"),
                    Map.of("brand", "Sony", "warrantyMonths", "12")
                )
            )
        ).payloadAs(ItemDto.class);
        Instant now = server.clock.instant();
        AuctionDto auction = ok(
            seller.call(
                MessageType.CREATE_AUCTION,
                new CreateAuctionRequest(item.id(), now, now.plus(Duration.ofMinutes(10)), 30L, 60L)
            )
        ).payloadAs(AuctionDto.class);
        assertEquals(AuctionStatus.OPEN, auction.status());
        server.tick();
        return auction;
    }

    // ---------- đăng ký / đăng nhập ----------

    @Test
    void registerThenLoginWorksOverTheSocket() throws Exception {
        TestClient client = connect();

        UserDto user = ok(
            client.call(
                MessageType.REGISTER,
                new RegisterRequest("alice", "secret", "alice@x.com", Role.BIDDER)
            )
        ).payloadAs(UserDto.class);
        assertEquals("alice", user.username());
        assertEquals(Role.BIDDER, user.role());

        LoginResponse login = ok(
            client.call(MessageType.LOGIN, new LoginRequest("alice", "secret"))
        ).payloadAs(LoginResponse.class);
        assertNotNull(login.token());
        assertEquals(user.id(), login.user().id());

        client.setToken(login.token());
        ok(client.call(MessageType.LIST_AUCTIONS, null));
    }

    @Test
    void registrationAndLoginErrorsHaveProtocolCodes() throws Exception {
        TestClient client = connect();
        ok(
            client.call(
                MessageType.REGISTER,
                new RegisterRequest("alice", "secret", "a@x.com", Role.BIDDER)
            )
        );

        assertError(
            ErrorCode.CONFLICT,
            client.call(
                MessageType.REGISTER,
                new RegisterRequest("alice", "other1", "b@x.com", Role.SELLER)
            )
        );
        assertError(
            ErrorCode.FORBIDDEN,
            client.call(
                MessageType.REGISTER,
                new RegisterRequest("mallory", "secret", "m@x.com", Role.ADMIN)
            )
        );
        assertError(
            ErrorCode.VALIDATION,
            client.call(MessageType.REGISTER, new RegisterRequest("bob", "secret", "", Role.BIDDER))
        );
        assertError(ErrorCode.BAD_REQUEST, client.call(MessageType.REGISTER, null));
        assertError(
            ErrorCode.UNAUTHENTICATED,
            client.call(MessageType.LOGIN, new LoginRequest("alice", "wrong"))
        );
        assertError(ErrorCode.UNAUTHENTICATED, client.call(MessageType.LIST_AUCTIONS, null));
    }

    @Test
    void malformedLinesGetBadRequestAndConnectionStaysOpen() throws Exception {
        TestClient client = connect();

        client.sendRaw("this is not json");
        assertError(ErrorCode.BAD_REQUEST, client.awaitResponse("")); // requestId rỗng

        client.sendRaw("{\"requestId\":\"r-1\",\"type\":\"NO_SUCH_COMMAND\"}");
        assertError(ErrorCode.BAD_REQUEST, client.awaitResponse("r-1"));

        ok(client.call(MessageType.PING, null)); // vẫn dùng tiếp được
    }

    // ---------- luồng đấu giá đầy đủ + realtime ----------

    @Test
    void fullAuctionFlowWithRealtimeUpdates() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        TestClient alice = userClient("alice", Role.BIDDER);
        TestClient bob = userClient("bob", Role.BIDDER);

        AuctionDto auction = runningAuction(seller);
        String id = auction.id();
        assertEquals(
            1,
            ok(seller.call(MessageType.LIST_MY_ITEMS, null))
                .payloadAs(ItemListResponse.class)
                .items()
                .size()
        );

        AuctionDto snapshot = ok(
            alice.call(MessageType.SUBSCRIBE, new SubscribeRequest(id))
        ).payloadAs(AuctionDto.class);
        assertEquals(AuctionStatus.RUNNING, snapshot.status());
        assertEquals("Sony", snapshot.item().attributes().get("brand"));
        ok(bob.call(MessageType.SUBSCRIBE, new SubscribeRequest(id)));

        // Alice đặt giá → Bob thấy ngay qua event, không cần hỏi lại server
        BidDto bid = ok(
            alice.call(MessageType.PLACE_BID, new PlaceBidRequest(id, money("150")))
        ).payloadAs(BidDto.class);
        BidPlacedPayload seenByBob = bob
            .awaitEvent(EventType.BID_PLACED)
            .payloadAs(BidPlacedPayload.class);
        assertEquals(bid.id(), seenByBob.bid().id());
        assertEquals(0, money("150").compareTo(seenByBob.currentPrice()));
        assertEquals(bid.bidderId(), seenByBob.leaderId());

        // Giá thấp hơn hoặc bằng → INVALID_BID; Seller không được đấu giá
        assertError(
            ErrorCode.INVALID_BID,
            bob.call(MessageType.PLACE_BID, new PlaceBidRequest(id, money("150")))
        );
        assertError(
            ErrorCode.FORBIDDEN,
            seller.call(MessageType.PLACE_BID, new PlaceBidRequest(id, money("999")))
        );

        // Anti-sniping: bid trong 30 giây cuối → gia hạn 60 giây, mọi người nhận AUCTION_EXTENDED
        Instant originalEnd = auction.endTime();
        server.clock.set(originalEnd.minusSeconds(10));
        BidDto bobBid = ok(
            bob.call(MessageType.PLACE_BID, new PlaceBidRequest(id, money("200")))
        ).payloadAs(BidDto.class);
        assertEquals(
            bobBid.id(),
            bob.awaitEvent(EventType.BID_PLACED).payloadAs(BidPlacedPayload.class).bid().id()
        );
        AuctionExtendedPayload extended = alice
            .awaitEvent(EventType.AUCTION_EXTENDED)
            .payloadAs(AuctionExtendedPayload.class);
        assertEquals(originalEnd.plusSeconds(60), extended.newEndTime());

        // Auto-bid: Alice đặt tối đa 300, bước 10 → hệ thống trả giá thay cô ấy lên 210
        AutoBidDto autoBid = ok(
            alice.call(
                MessageType.SET_AUTO_BID,
                new SetAutoBidRequest(id, money("300"), money("10"))
            )
        ).payloadAs(AutoBidDto.class);
        assertEquals(0, money("300").compareTo(autoBid.maxBid()));
        BidPlacedPayload autoPlaced = bob
            .awaitEvent(EventType.BID_PLACED)
            .payloadAs(BidPlacedPayload.class);
        assertEquals(bid.bidderId(), autoPlaced.leaderId());
        assertEquals(0, money("210").compareTo(autoPlaced.currentPrice()));

        // Lịch sử bid (cho line chart) tăng dần theo thời gian
        BidHistoryResponse history = ok(
            bob.call(MessageType.GET_BID_HISTORY, new AuctionIdRequest(id))
        ).payloadAs(BidHistoryResponse.class);
        assertEquals(
            List.of("150.00", "200.00", "210.00"),
            history
                .bids()
                .stream()
                .map(b -> b.amount().setScale(2).toPlainString())
                .toList()
        );

        // Hết giờ → scheduler đóng phiên, xác định người thắng, báo cho mọi người
        server.clock.set(extended.newEndTime());
        server.tick();
        AuctionFinishedPayload finished = bob
            .awaitEvent(EventType.AUCTION_FINISHED)
            .payloadAs(AuctionFinishedPayload.class);
        assertEquals(bid.bidderId(), finished.winnerId());
        assertError(
            ErrorCode.AUCTION_CLOSED,
            bob.call(MessageType.PLACE_BID, new PlaceBidRequest(id, money("500")))
        );

        // Chỉ người thắng (hoặc Admin) xác nhận thanh toán
        assertError(
            ErrorCode.FORBIDDEN,
            bob.call(MessageType.PAY_AUCTION, new AuctionIdRequest(id))
        );
        AuctionDto paid = ok(
            alice.call(MessageType.PAY_AUCTION, new AuctionIdRequest(id))
        ).payloadAs(AuctionDto.class);
        assertEquals(AuctionStatus.PAID, paid.status());
    }

    @Test
    void unsubscribedClientReceivesNothing() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        TestClient alice = userClient("alice", Role.BIDDER);
        TestClient bob = userClient("bob", Role.BIDDER);
        String id = runningAuction(seller).id();

        ok(bob.call(MessageType.SUBSCRIBE, new SubscribeRequest(id)));
        ok(bob.call(MessageType.UNSUBSCRIBE, new SubscribeRequest(id)));
        ok(alice.call(MessageType.PLACE_BID, new PlaceBidRequest(id, money("150"))));

        assertNull(bob.pollEvent(300));
    }

    @Test
    void sellerManagesItemsAndAuctions() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        TestClient bidder = userClient("bidder", Role.BIDDER);

        assertError(
            ErrorCode.FORBIDDEN,
            bidder.call(
                MessageType.CREATE_ITEM,
                new ItemRequest(
                    null,
                    ItemType.ART,
                    "Art",
                    "d",
                    money("10"),
                    Map.of("artist", "An", "creationYear", "1999")
                )
            )
        );
        assertError(
            ErrorCode.VALIDATION,
            seller.call(
                MessageType.CREATE_ITEM,
                new ItemRequest(
                    null,
                    ItemType.VEHICLE,
                    "Car",
                    "d",
                    money("10"),
                    Map.of("make", "Toyota")
                )
            )
        );

        ItemDto item = ok(
            seller.call(
                MessageType.CREATE_ITEM,
                new ItemRequest(
                    null,
                    ItemType.ART,
                    "Art",
                    "d",
                    money("10"),
                    Map.of("artist", "An", "creationYear", "1999")
                )
            )
        ).payloadAs(ItemDto.class);
        ItemDto updated = ok(
            seller.call(
                MessageType.UPDATE_ITEM,
                new ItemRequest(item.id(), ItemType.ART, "Art v2", "d2", money("20"), null)
            )
        ).payloadAs(ItemDto.class);
        assertEquals("Art v2", updated.name());
        assertEquals("An", updated.attributes().get("artist"));

        Instant now = server.clock.instant();
        AuctionDto auction = ok(
            seller.call(
                MessageType.CREATE_AUCTION,
                new CreateAuctionRequest(item.id(), now, now.plusSeconds(600), null, null)
            )
        ).payloadAs(AuctionDto.class);
        assertError(
            ErrorCode.CONFLICT,
            seller.call(
                MessageType.DELETE_ITEM,
                new com.auction.contract.request.ItemIdRequest(item.id())
            )
        );
        assertEquals(
            1,
            ok(seller.call(MessageType.LIST_AUCTIONS, new ListAuctionsRequest(null, true)))
                .payloadAs(AuctionListResponse.class)
                .auctions()
                .size()
        );

        AuctionDto canceled = ok(
            seller.call(MessageType.CANCEL_AUCTION, new AuctionIdRequest(auction.id()))
        ).payloadAs(AuctionDto.class);
        assertEquals(AuctionStatus.CANCELED, canceled.status());
        assertEquals(
            1,
            ok(
                bidder.call(
                    MessageType.LIST_AUCTIONS,
                    new ListAuctionsRequest(AuctionStatus.CANCELED, null)
                )
            )
                .payloadAs(AuctionListResponse.class)
                .auctions()
                .size()
        );
        assertError(
            ErrorCode.NOT_FOUND,
            bidder.call(MessageType.GET_AUCTION, new AuctionIdRequest("missing"))
        );
    }

    // ---------- admin ----------

    @Test
    void adminBlocksAndUnblocksUser() throws Exception {
        server.config
            .users()
            .save(
                new Admin(
                    "admin-1",
                    "admin",
                    server.config.passwordHasher().hash("adminpw"),
                    "admin@x.com"
                )
            );
        TestClient admin = connect();
        admin.setToken(
            ok(admin.call(MessageType.LOGIN, new LoginRequest("admin", "adminpw")))
                .payloadAs(LoginResponse.class)
                .token()
        );
        TestClient bob = userClient("bob", Role.BIDDER);

        List<UserDto> users = ok(admin.call(MessageType.LIST_USERS, null))
            .payloadAs(UserListResponse.class)
            .users();
        String bobId = users
            .stream()
            .filter(u -> u.username().equals("bob"))
            .findFirst()
            .orElseThrow()
            .id();
        assertError(ErrorCode.FORBIDDEN, bob.call(MessageType.LIST_USERS, null));

        ok(admin.call(MessageType.BLOCK_USER, new UserIdRequest(bobId)));
        assertTrue(
            ok(admin.call(MessageType.LIST_USERS, null))
                .payloadAs(UserListResponse.class)
                .users()
                .stream()
                .filter(UserDto::blocked)
                .allMatch(u -> u.id().equals(bobId))
        );
        assertError(ErrorCode.UNAUTHENTICATED, bob.call(MessageType.LIST_AUCTIONS, null));
        assertError(
            ErrorCode.FORBIDDEN,
            bob.call(MessageType.LOGIN, new LoginRequest("bob", "secret"))
        );

        ok(admin.call(MessageType.UNBLOCK_USER, new UserIdRequest(bobId)));
        ok(bob.call(MessageType.LOGIN, new LoginRequest("bob", "secret")));
    }

    // ---------- đồng thời ----------

    @Test
    void simultaneousEqualBidsFromManyClientsHaveExactlyOneWinner() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        String id = runningAuction(seller).id();
        int bidders = 12;
        List<TestClient> clientsList = new ArrayList<>();
        for (int i = 0; i < bidders; i++) {
            clientsList.add(userClient("bidder" + i, Role.BIDDER));
        }

        ExecutorService pool = Executors.newFixedThreadPool(bidders);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Response>> results = new ArrayList<>();
        for (TestClient client : clientsList) {
            results.add(
                pool.submit(() -> {
                    go.await();
                    return client.call(
                        MessageType.PLACE_BID,
                        new PlaceBidRequest(id, money("500"))
                    );
                })
            );
        }
        go.countDown();
        int accepted = 0;
        for (Future<Response> result : results) {
            Response response = result.get(10, TimeUnit.SECONDS);
            if (response.success()) {
                accepted++;
            } else {
                assertEquals(ErrorCode.INVALID_BID, response.error());
            }
        }
        pool.shutdown();

        assertEquals(1, accepted, "chỉ một người được nhận giá 500");
        AuctionDto after = ok(
            seller.call(MessageType.GET_AUCTION, new AuctionIdRequest(id))
        ).payloadAs(AuctionDto.class);
        assertEquals(1, after.bidCount());
        assertEquals(0, money("500").compareTo(after.currentPrice()));
    }

    @Test
    void concurrentIncreasingBidsNeverRollBackThePrice() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        String id = runningAuction(seller).id();
        int bidders = 10;
        List<TestClient> clientsList = new ArrayList<>();
        for (int i = 0; i < bidders; i++) {
            clientsList.add(userClient("buyer" + i, Role.BIDDER));
        }

        ExecutorService pool = Executors.newFixedThreadPool(bidders);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Response>> results = new ArrayList<>();
        for (int i = 0; i < bidders; i++) {
            TestClient client = clientsList.get(i);
            BigDecimal amount = money(String.valueOf(200 + i * 10));
            results.add(
                pool.submit(() -> {
                    go.await();
                    return client.call(MessageType.PLACE_BID, new PlaceBidRequest(id, amount));
                })
            );
        }
        go.countDown();
        for (Future<Response> result : results) {
            result.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        AuctionDto after = ok(
            seller.call(MessageType.GET_AUCTION, new AuctionIdRequest(id))
        ).payloadAs(AuctionDto.class);
        assertEquals(
            0,
            money("290").compareTo(after.currentPrice()),
            "giá cuối phải là giá cao nhất được gửi"
        );
        List<BidDto> history = ok(
            seller.call(MessageType.GET_BID_HISTORY, new AuctionIdRequest(id))
        )
            .payloadAs(BidHistoryResponse.class)
            .bids();
        for (int i = 1; i < history.size(); i++) {
            assertTrue(
                history
                    .get(i)
                    .amount()
                    .compareTo(history.get(i - 1).amount()) > 0,
                "lịch sử bid phải tăng dần: " + history
            );
        }
        assertEquals(after.leaderId(), history.get(history.size() - 1).bidderId());
    }

    // ---------- lưu trữ ----------

    @Test
    void dataSurvivesServerRestart() throws Exception {
        userClient("alice", Role.BIDDER);
        server.close();

        server = new TestServer(server.db, false);
        TestClient client = connect();
        ok(client.call(MessageType.LOGIN, new LoginRequest("alice", "secret")));
    }

    @Test
    void demoDataIsSeededOnFirstStart() throws Exception {
        server.close();
        server = new TestServer(TestServer.newInMemoryDatabase(), true);
        TestClient client = connect();
        client.setToken(
            ok(client.call(MessageType.LOGIN, new LoginRequest("bidder1", "123456")))
                .payloadAs(LoginResponse.class)
                .token()
        );

        assertEquals(
            3,
            ok(client.call(MessageType.LIST_AUCTIONS, null))
                .payloadAs(AuctionListResponse.class)
                .auctions()
                .size()
        );
    }

    @Test
    void invalidDataIsReportedAsValidationNotInternalError() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        TestClient bob = userClient("bob", Role.BIDDER);
        String auctionId = runningAuction(seller).id();
        ok(bob.call(MessageType.PLACE_BID, new PlaceBidRequest(auctionId, money("100"))));

        for (String amount : List.of("100.001", "100000000000000000000")) {
            assertError(ErrorCode.VALIDATION,
                    bob.call(MessageType.PLACE_BID, new PlaceBidRequest(auctionId, money(amount))));
        }
        assertError(ErrorCode.VALIDATION, seller.call(MessageType.CREATE_ITEM,
                new ItemRequest(null, ItemType.ART, "n".repeat(300), "d", money("1"),
                        Map.of("artist", "a", "creationYear", "2000"))));
    }

    @Test
    void responsesCarryUsernamesForDisplay() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        TestClient bob = userClient("bob", Role.BIDDER);
        String auctionId = runningAuction(seller).id();
        BidDto bid = ok(bob.call(MessageType.PLACE_BID,
                new PlaceBidRequest(auctionId, money("150")))).payloadAs(BidDto.class);
        assertEquals("bob", bid.bidderName());

        AuctionDto auction = ok(bob.call(MessageType.GET_AUCTION,
                new AuctionIdRequest(auctionId))).payloadAs(AuctionDto.class);
        assertEquals("seller", auction.sellerName());
        assertEquals("bob", auction.leaderName());
        assertEquals("bob", ok(bob.call(MessageType.GET_BID_HISTORY,
                new AuctionIdRequest(auctionId))).payloadAs(BidHistoryResponse.class)
                .bids().get(0).bidderName());
    }

    // ---------- chuyển chế độ mua/bán ----------

    @Test
    void autoBidKeepsRunningAfterSwitchingToSelling() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        TestClient lan = userClient("lan", Role.BIDDER);
        TestClient bob = userClient("bob", Role.BIDDER);
        String auctionId = runningAuction(seller).id();
        ok(lan.call(MessageType.SET_AUTO_BID,
                new SetAutoBidRequest(auctionId, money("500"), money("10"))));

        ok(lan.call(MessageType.SWITCH_ROLE,
                new com.auction.contract.request.SwitchRoleRequest(Role.SELLER)));
        ok(bob.call(MessageType.PLACE_BID, new PlaceBidRequest(auctionId, money("150"))));

        AuctionDto auction = ok(bob.call(MessageType.GET_AUCTION,
                new AuctionIdRequest(auctionId))).payloadAs(AuctionDto.class);
        assertEquals("lan", auction.leaderName());
        assertEquals(0, money("160").compareTo(auction.currentPrice()));
    }

    @Test
    void oneAccountCanSwitchBetweenBuyingAndSellingWithoutLoggingInAgain() throws Exception {
        TestClient seller = userClient("seller", Role.SELLER);
        String othersAuction = runningAuction(seller).id();

        TestClient lan = connect();
        UserDto registered = ok(lan.call(MessageType.REGISTER,
                new RegisterRequest("lan", "secret", "lan@gmail.com", null))).payloadAs(UserDto.class);
        assertEquals(Role.BIDDER, registered.role(), "tài khoản mới mặc định là người mua");
        lan.setToken(ok(lan.call(MessageType.LOGIN, new LoginRequest("lan", "secret")))
                .payloadAs(LoginResponse.class).token());

        // Người mua chưa bán được; chuyển sang chế độ bán bằng CÙNG token
        assertError(ErrorCode.FORBIDDEN, lan.call(MessageType.LIST_MY_ITEMS, null));
        UserDto asSeller = ok(lan.call(MessageType.SWITCH_ROLE,
                new com.auction.contract.request.SwitchRoleRequest(Role.SELLER))).payloadAs(UserDto.class);
        assertEquals(Role.SELLER, asSeller.role());
        assertEquals(registered.id(), asSeller.id());
        String ownAuction = runningAuction(lan).id();
        assertError(ErrorCode.FORBIDDEN,
                lan.call(MessageType.PLACE_BID, new PlaceBidRequest(othersAuction, money("150"))));

        // Quay lại chế độ mua: đặt giá phiên người khác được, phiên của chính mình thì không
        ok(lan.call(MessageType.SWITCH_ROLE, new com.auction.contract.request.SwitchRoleRequest(Role.BIDDER)));
        ok(lan.call(MessageType.PLACE_BID, new PlaceBidRequest(othersAuction, money("150"))));
        assertError(ErrorCode.INVALID_BID,
                lan.call(MessageType.PLACE_BID, new PlaceBidRequest(ownAuction, money("150"))));
        assertError(ErrorCode.VALIDATION, lan.call(MessageType.SWITCH_ROLE,
                new com.auction.contract.request.SwitchRoleRequest(Role.ADMIN)));
    }

    @Test
    void registrationRejectsBadEmailAndVietnameseTypedPassword() throws Exception {
        TestClient client = connect();
        assertError(ErrorCode.VALIDATION, client.call(MessageType.REGISTER,
                new RegisterRequest("minh", "secret", "minh-at-gmail", null)));
        assertError(ErrorCode.VALIDATION, client.call(MessageType.REGISTER,
                new RegisterRequest("minh", "mậtkhẩu1", "minh@gmail.com", null)));
        assertError(ErrorCode.VALIDATION, client.call(MessageType.REGISTER,
                new RegisterRequest("admin", "secret", "fake@gmail.com", null)));
        ok(client.call(MessageType.REGISTER, new RegisterRequest("minh", "secret", "minh@congty.com.vn", null)));
    }

    @Test
    void adminAccountExistsEvenWhenUsersRegisteredBeforeTheFirstSeed() throws Exception {
        // database cũ: đã có người dùng nên dữ liệu demo không nạp, nhưng vẫn phải có admin
        userClient("early", Role.BIDDER);
        server.close();
        server = new TestServer(server.db, true);

        TestClient admin = connect();
        LoginResponse login = ok(admin.call(MessageType.LOGIN, new LoginRequest("admin", "admin123")))
                .payloadAs(LoginResponse.class);
        assertEquals(Role.ADMIN, login.user().role());
    }
}
