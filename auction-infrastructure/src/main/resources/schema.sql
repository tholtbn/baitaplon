CREATE TABLE IF NOT EXISTS users (
                                     id VARCHAR(64) PRIMARY KEY,
    username VARCHAR(64) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    role VARCHAR(16) NOT NULL
    );

CREATE TABLE IF NOT EXISTS items (
                                     id VARCHAR(64) PRIMARY KEY,
    seller_id VARCHAR(64) NOT NULL REFERENCES users(id),
    name VARCHAR(255) NOT NULL,
    description VARCHAR(2000),
    starting_price DECIMAL(19,2) NOT NULL,
    type VARCHAR(32) NOT NULL,
    attributes VARCHAR(2000) NOT NULL
    );

CREATE TABLE IF NOT EXISTS auctions (
                                        id VARCHAR(64) PRIMARY KEY,
    item_id VARCHAR(64) NOT NULL REFERENCES items(id),
    seller_id VARCHAR(64) NOT NULL,
    starting_price DECIMAL(19,2) NOT NULL,
    current_price DECIMAL(19,2) NOT NULL,
    leader_id VARCHAR(64),
    start_time TIMESTAMP WITH TIME ZONE NOT NULL,
    end_time TIMESTAMP WITH TIME ZONE NOT NULL,
                           sniping_window_sec BIGINT NOT NULL DEFAULT 0,
                           sniping_extension_sec BIGINT NOT NULL DEFAULT 0,
                           status VARCHAR(16) NOT NULL
    );

CREATE TABLE IF NOT EXISTS bids (
                                    id VARCHAR(64) PRIMARY KEY,
    auction_id VARCHAR(64) NOT NULL REFERENCES auctions(id),
    bidder_id VARCHAR(64) NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    placed_at TIMESTAMP WITH TIME ZONE NOT NULL
                            );
CREATE INDEX IF NOT EXISTS idx_bids_auction ON bids (auction_id, placed_at);

CREATE TABLE IF NOT EXISTS auto_bids (
                                         auction_id VARCHAR(64) NOT NULL,
    bidder_id VARCHAR(64) NOT NULL,
    max_bid DECIMAL(19,2) NOT NULL,
    increment DECIMAL(19,2) NOT NULL,
    registered_at TIMESTAMP WITH TIME ZONE NOT NULL,
                                PRIMARY KEY (auction_id, bidder_id)
    );

CREATE TABLE IF NOT EXISTS blocked_users (
                                             user_id VARCHAR(64) PRIMARY KEY
    );