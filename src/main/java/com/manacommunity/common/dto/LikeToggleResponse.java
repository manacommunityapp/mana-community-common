package com.manacommunity.common.dto;

public record LikeToggleResponse(
    int likesCount,
    boolean liked
) {}
