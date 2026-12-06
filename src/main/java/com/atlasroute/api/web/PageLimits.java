package com.atlasroute.api.web;

public final class PageLimits {

    public static final int MAX_SIZE = 100;
    public static final int MAX_PAGE = Integer.MAX_VALUE / MAX_SIZE - 1;

    private PageLimits() {
    }
}
