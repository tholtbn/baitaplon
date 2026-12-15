-- Schema của hệ thống đấu giá. Chỉ dùng SQL chuẩn (chạy được trên H2 và các database JDBC khác).
-- Thời điểm lưu dạng BIGINT = số mili-giây từ epoch (UTC), tránh lệch múi giờ giữa các máy.
-- Tiền lưu DECIMAL(19,2).

CREATE TABLE users (
    id            VARCHAR(64)  NOT NULL PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    role          VARCHAR(16)  NOT NULL
);

CREATE TABLE items (
    id             VARCHAR(64)   NOT NULL PRIMARY KEY,
    seller_id      VARCHAR(64)   NOT NULL REFERENCES users (id),
    name           VARCHAR(255)  NOT NULL,
    description    VARCHAR(2000),
    starting_price DECIMAL(19,2) NOT NULL,
    item_type      VARCHAR(32)   NOT NULL,
    attributes     VARCHAR(2000) NOT NULL
);

CREATE TABLE auctions (
    id                    VARCHAR(64)   NOT NULL PRIMARY KEY,
    item_id               VARCHAR(64)   NOT NULL REFERENCES items (id),
    seller_id             VARCHAR(64)   NOT NULL,
    starting_price        DECIMAL(19,2) NOT NULL,
    current_price         DECIMAL(19,2) NOT NULL,
    leader_id             VARCHAR(64),
    start_time            BIGINT        NOT NULL,
    end_time              BIGINT        NOT NULL,
    sniping_window_sec    BIGINT        NOT NULL,
    sniping_extension_sec BIGINT        NOT NULL,
    status                VARCHAR(16)   NOT NULL
);

CREATE TABLE bids (
    id         VARCHAR(64)   NOT NULL PRIMARY KEY,
    auction_id VARCHAR(64)   NOT NULL REFERENCES auctions (id),
    bidder_id  VARCHAR(64)   NOT NULL,
    amount     DECIMAL(19,2) NOT NULL,
    placed_at  BIGINT        NOT NULL
);

CREATE INDEX idx_bids_auction ON bids (auction_id, placed_at);

CREATE TABLE auto_bids (
    auction_id    VARCHAR(64)   NOT NULL,
    bidder_id     VARCHAR(64)   NOT NULL,
    max_bid       DECIMAL(19,2) NOT NULL,
    bid_increment DECIMAL(19,2) NOT NULL,
    registered_at BIGINT        NOT NULL,
    PRIMARY KEY (auction_id, bidder_id)
);

CREATE TABLE blocked_users (
    user_id VARCHAR(64) NOT NULL PRIMARY KEY
);
