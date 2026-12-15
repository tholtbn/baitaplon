package com.auction.contract.dto;

import com.auction.contract.vocab.Role;

/** Tài khoản. {@code blocked} chỉ có ý nghĩa trong danh sách người dùng của Admin. */
public record UserDto(String id, String username, String email, Role role, boolean blocked) {}
