package com.atlasroute.api.user;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("atlasroute.admin")
public record AdminProperties(String name, String email, String password) {
}
