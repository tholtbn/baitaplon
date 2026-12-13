package com.auction.contract.response;

import com.auction.contract.dto.UserDto;
import java.util.List;

/** Trả về của LIST_USERS (chỉ ADMIN). */
public record UserListResponse(List<UserDto> users) {}
