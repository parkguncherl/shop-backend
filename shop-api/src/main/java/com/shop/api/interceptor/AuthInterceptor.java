package com.shop.api.interceptor;

import com.shop.api.biz.system.service.AuthTokenService;
import com.shop.api.biz.system.service.JwtService;
import com.shop.api.config.JwtTokenProvider;
import com.shop.api.frontWeb.service.GuestTokenService;
import com.shop.core.annotations.NotAuthRequired;
import com.shop.core.entity.AuthToken;
import com.shop.core.entity.GuestToken;
import com.shop.core.entity.User;
import com.shop.core.enums.ApiResultCode;
import com.shop.core.enums.GlobalConst;
import com.shop.core.enums.JwtSessionAttribute;
import com.shop.core.vo.response.ApiResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String GUEST_TOKEN_HEADER = "X-Guest-Token";

    /** 게스트 토큰 검증 대상 경로 (context path 제외) */
    private static final String FRONT_WEB_PATH = "/frontWeb";

    /** 정적 공통코드 조회 : 호출이 잦지만 부하가 낮아 rate limit 제외 (partnerCode 는 partnerCodeByUk 도 포함) */
    private static final List<String> RATE_LIMIT_EXCLUDED_PATHS = List.of(
            "/frontWeb/webCommon/partnerCode",
            "/frontWeb/webCommon/lower",
            "/frontWeb/webCommon/getCodeName"
    );

    private static final String RATE_LIMIT_EXCEEDED_BODY =
            "{\"resultCode\":429,\"resultMessage\":\"요청 횟수를 초과했습니다.\"}\n";

    private final JwtService jwtService;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuthTokenService authTokenService;
    private final GuestTokenService guestTokenService;

    /** local 프로필에서는 rate limit(429) 미적용 (Host 헤더는 클라이언트가 조작할 수 있어 프로필로 판단) */
    private final boolean rateLimitEnabled;

    public AuthInterceptor(JwtService jwtService,
                           JwtTokenProvider jwtTokenProvider,
                           AuthTokenService authTokenService,
                           GuestTokenService guestTokenService,
                           Environment environment) {
        this.jwtService = jwtService;
        this.jwtTokenProvider = jwtTokenProvider;
        this.authTokenService = authTokenService;
        this.guestTokenService = guestTokenService;
        this.rateLimitEnabled = !environment.matchesProfiles("local");
    }

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request,
                             @NonNull HttpServletResponse response,
                             @NonNull Object handler) throws Exception {

        if (HttpMethod.OPTIONS.matches(request.getMethod())) return true;
        if (!(handler instanceof HandlerMethod method)) return true;

        if (method.hasMethodAnnotation(NotAuthRequired.class)) {
            // context path(/shop-ap) 를 제외한 경로로 비교
            String path = request.getServletPath();
            return !path.startsWith(FRONT_WEB_PATH) || authenticateGuest(request, response, path);
        }
        return authenticateMember(request, response);
    }

    // ─── 관리자(회원) 인증 ─────────────────────────────────────────
    // 기존과 동일하게 HTTP 200 + resultCode 로 응답
    private boolean authenticateMember(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String accessToken = resolveBearerToken(request.getHeader("Authorization"));

        if (!StringUtils.hasLength(accessToken)) {
            log.warn(">>>>>> {}", ApiResultCode.NOT_FOUND_TOKEN.getResultMessage());
            return reject(response, HttpStatus.OK, ApiResultCode.NOT_FOUND_TOKEN);
        }
        if (!jwtService.isValidToken(accessToken)) {
            return reject(response, HttpStatus.OK, ApiResultCode.TOKEN_UNAVAILABLE);
        }

        User user = jwtService.getUser(accessToken);

        ApiResultCode expired = checkTokenExpired(user.getId(), accessToken);
        if (expired != null) {
            return reject(response, HttpStatus.OK, expired);
        }

        request.setAttribute(JwtSessionAttribute.ACCESS_TOKEN.name(), accessToken);
        request.setAttribute(JwtSessionAttribute.USER_ID.name(), user.getId());
        request.setAttribute(JwtSessionAttribute.USER_LOGIN_ID.name(), user.getLoginId());
        request.setAttribute(JwtSessionAttribute.USER.name(), user);
        return true;
    }

    /** "Bearer " 접두사가 있으면 제거 (없으면 헤더 값을 그대로 토큰으로 사용) */
    private String resolveBearerToken(String header) {
        if (header == null) return null;
        return header.startsWith(BEARER_PREFIX) ? header.substring(BEARER_PREFIX.length()) : header;
    }

    /** DB에 저장된 토큰 기준 만료 여부. 만료면 해당 결과코드, 아니면 null */
    private ApiResultCode checkTokenExpired(Integer userId, String accessToken) {
        AuthToken authToken = authTokenService.selectAuthTokenByUserId(userId);
        if (authToken == null || !accessToken.equals(authToken.getAccessToken())) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(authToken.getAccessTokenExpireDateTime())) {
            return ApiResultCode.ACCESS_TOKEN_EXPIRED;
        }
        if (now.isAfter(authToken.getRefreshTokenExpireDateTime())) {
            return ApiResultCode.TOKEN_EXPIRED;
        }
        return null;
    }

    // ─── FO 게스트 토큰 인증 ───────────────────────────────────────
    // 기존과 동일하게 HTTP 401 / 429 로 응답
    private boolean authenticateGuest(HttpServletRequest request, HttpServletResponse response, String path) throws IOException {
        String guestToken = resolveGuestToken(request);

        if (!StringUtils.hasLength(guestToken)) {
            return reject(response, HttpStatus.UNAUTHORIZED, ApiResultCode.NOT_FOUND_TOKEN);
        }
        if (!jwtTokenProvider.validateGuestToken(guestToken)) {
            return reject(response, HttpStatus.UNAUTHORIZED, ApiResultCode.TOKEN_UNAVAILABLE);
        }

        String guestId = jwtTokenProvider.getGuestId(guestToken);

        if (rateLimitEnabled && !isRateLimitExcluded(path) && !guestTokenService.checkRateLimit(guestId)) {
            log.warn(">>>>>> Rate Limit 초과 : {}", guestId);
            writeJson(response, HttpStatus.TOO_MANY_REQUESTS, RATE_LIMIT_EXCEEDED_BODY);
            return false;
        }

        Integer partnerId = jwtTokenProvider.getPartnerId(guestToken);
        if (partnerId == null) {
            // 구 토큰(partnerId claim 없음) → DB fallback
            GuestToken saved = guestTokenService.findByGuestId(guestId);
            if (saved != null) partnerId = saved.getPartnerId();
        }

        // GuestUserResolver 에서 사용
        request.setAttribute("GUEST_ID", guestId);
        request.setAttribute("PARTNER_ID", partnerId);
        request.setAttribute("CLIENT_IP", jwtTokenProvider.getClientIp(guestToken));
        return true;
    }

    /** X-Guest-Token 헤더 우선, 없으면 쿠키에서 조회 */
    private String resolveGuestToken(HttpServletRequest request) {
        String headerToken = request.getHeader(GUEST_TOKEN_HEADER);
        if (headerToken != null) return headerToken;

        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie cookie : cookies) {
            if (GlobalConst.GUEST_TOKEN.getCode().equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private boolean isRateLimitExcluded(String path) {
        for (String excluded : RATE_LIMIT_EXCLUDED_PATHS) {
            if (path.startsWith(excluded)) return true;
        }
        return false;
    }

    // ─── 응답 작성 ─────────────────────────────────────────────────
    private boolean reject(HttpServletResponse response, HttpStatus status, ApiResultCode resultCode) throws IOException {
        writeJson(response, status, new ApiResponse<>(resultCode).toString());
        return false;
    }

    private void writeJson(HttpServletResponse response, HttpStatus status, String body) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(body);
    }
}
