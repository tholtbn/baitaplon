// request/SwitchRoleRequest.java  (SWITCH_ROLE: chuyển giữa chế độ mua BIDDER và bán SELLER)
package com.auction.contract.request;

import com.auction.contract.vocab.Role;

public record SwitchRoleRequest(Role role) {}
