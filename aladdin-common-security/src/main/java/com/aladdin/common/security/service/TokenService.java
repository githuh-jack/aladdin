package com.aladdin.common.security.service;

import com.aladdin.common.core.constant.RedisKeyConstant;
import com.aladdin.common.security.config.SecurityProperties;
import com.aladdin.common.redis.RedisService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * JWT Token服务
 *
 * @author cles
 * @date 2026/05/06
 */
@Component
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    /** 默认应用编码(后台管理系统) */
    public static final String DEFAULT_APP_CODE = "system";

    private final SecurityProperties securityProperties;
    private final RedisService redisService;
    private SecretKey secretKey;

    public TokenService(SecurityProperties securityProperties, RedisService redisService) {
        this.securityProperties = securityProperties;
        this.redisService = redisService;
    }

    @PostConstruct
    public void init() {
        String secret = securityProperties.getToken().getSecret();
        if (secret == null || secret.trim().isEmpty()
                || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT密钥未配置或长度不足32字节，请通过环境变量 ALADDIN_JWT_SECRET 注入");
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * 创建Token
     * 同一用户在多个应用(后台/传信纸船/项目管理)下的id可能重复，
     * 因此Redis中的登录态按 appCode + userId 隔离
     */
    public String createToken(Long userId, String username, Map<String, Object> claims) {
        Date now = new Date();
        long expireMs = securityProperties.getToken().getExpireMinutes() * 60 * 1000L;
        Date expireDate = new Date(now.getTime() + expireMs);

        Map<String, Object> safeClaims = claims == null ? new HashMap<>() : claims;
        String appCode = resolveAppCode(safeClaims);

        String token = Jwts.builder()
                .setSubject(String.valueOf(userId))
                .claim("username", username)
                .addClaims(safeClaims)
                .setIssuedAt(now)
                .setExpiration(expireDate)
                .signWith(secretKey, SignatureAlgorithm.HS256)
                .compact();

        redisService.set(tokenKey(appCode, userId), token, securityProperties.getToken().getExpireMinutes(), TimeUnit.MINUTES);
        redisService.set(RedisKeyConstant.LOGIN_USER + appCode + ":" + userId, username, securityProperties.getToken().getExpireMinutes(), TimeUnit.MINUTES);

        return token;
    }

    /**
     * 解析Token
     */
    public Claims parseToken(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(secretKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /**
     * 验证Token
     */
    public boolean validateToken(String token) {
        try {
            Claims claims = parseToken(token);
            Long userId = Long.parseLong(claims.getSubject());
            String appCode = resolveAppCode(claims);
            String cachedToken = redisService.get(tokenKey(appCode, userId));
            if (cachedToken == null || !cachedToken.equals(token)) {
                log.warn("Token已失效或已被踢出: appCode={}, userId={}", appCode, userId);
                return false;
            }
            return true;
        } catch (Exception e) {
            log.warn("Token验证失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 从Token获取用户ID
     */
    public Long getUserId(String token) {
        Claims claims = parseToken(token);
        return Long.parseLong(claims.getSubject());
    }

    /**
     * 从Token获取用户名
     */
    public String getUsername(String token) {
        Claims claims = parseToken(token);
        return claims.get("username", String.class);
    }

    /**
     * 从Token获取应用编码
     */
    public String getAppCode(String token) {
        return resolveAppCode(parseToken(token));
    }

    /**
     * 刷新Token（续期），保留原Token中的应用/用户类型等声明
     */
    public String refreshToken(String token) {
        try {
            Claims claims = parseToken(token);
            Long userId = Long.parseLong(claims.getSubject());
            String username = claims.get("username", String.class);
            String appCode = resolveAppCode(claims);

            long expireMs = securityProperties.getToken().getExpireMinutes() * 60 * 1000L;
            long remaining = claims.getExpiration().getTime() - System.currentTimeMillis();

            if (remaining < expireMs / 2) {
                Map<String, Object> newClaims = new HashMap<>();
                copyClaim(claims, newClaims, "appCode");
                copyClaim(claims, newClaims, "sysUserId");
                copyClaim(claims, newClaims, "userType");
                copyClaim(claims, newClaims, "permissions");
                copyClaim(claims, newClaims, "openApiAppId");
                newClaims.putIfAbsent("appCode", appCode);
                return createToken(userId, username, newClaims);
            }

            redisService.expire(tokenKey(appCode, userId), securityProperties.getToken().getExpireMinutes(), TimeUnit.MINUTES);
            redisService.expire(RedisKeyConstant.LOGIN_USER + appCode + ":" + userId, securityProperties.getToken().getExpireMinutes(), TimeUnit.MINUTES);
            return token;
        } catch (Exception e) {
            log.warn("Token刷新失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 移除Token（踢出用户，兼容旧调用：默认后台管理系统）
     */
    public void removeToken(Long userId) {
        removeToken(DEFAULT_APP_CODE, userId);
    }

    /**
     * 移除Token（按应用隔离）
     */
    public void removeToken(String appCode, Long userId) {
        String code = appCode == null || appCode.isEmpty() ? DEFAULT_APP_CODE : appCode;
        redisService.delete(tokenKey(code, userId));
        redisService.delete(RedisKeyConstant.LOGIN_USER + code + ":" + userId);
    }

    private String tokenKey(String appCode, Long userId) {
        return RedisKeyConstant.LOGIN_TOKEN + appCode + ":" + userId;
    }

    private String resolveAppCode(Map<String, ?> claims) {
        Object value = claims == null ? null : claims.get("appCode");
        if (value == null || value.toString().trim().isEmpty()) {
            return DEFAULT_APP_CODE;
        }
        return value.toString();
    }

    private void copyClaim(Claims claims, Map<String, Object> target, String key) {
        Object value = claims.get(key);
        if (value != null) {
            target.put(key, value);
        }
    }

    public long getExpireMinutes() {
        return securityProperties.getToken().getExpireMinutes();
    }

    /**
     * Token是否过期
     */
    public boolean isTokenExpired(String token) {
        try {
            Claims claims = parseToken(token);
            return claims.getExpiration().before(new Date());
        } catch (Exception e) {
            return true;
        }
    }
}
