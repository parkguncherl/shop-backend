package com.shop.api.frontWeb.service;

import com.shop.api.config.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Value;
import com.shop.core.entity.GuestRateLimit;
import com.shop.core.frontWeb.dao.GuestRateLimitDao;
import com.shop.core.frontWeb.dao.GuestTokenDao;
import com.shop.core.frontWeb.vo.request.GuestTokenRequest;
import com.shop.core.frontWeb.vo.response.GuestTokenResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GuestTokenService {

    private final GuestTokenDao guestTokenDao;
    private final GuestRateLimitDao guestRateLimitDao;
    private final JwtTokenProvider jwtTokenProvider;

    private static final int RATE_LIMIT_COUNT = 100;

    /** FO 게스트 토큰 기본 partner_id (셀러 스코핑 기준). 설정파일(application-*.properties)에서 주입, 기본 3 */
    @Value("${shop.front.default-partner-id:3}")
    private Integer defaultPartnerId;

    /**
     * Guest Token 발급
     */
    public GuestTokenResponse.GuestTokenInfo issueGuestToken(GuestTokenRequest.Issue request) {

        String guestId    = "GUEST_" + UUID.randomUUID().toString().replace("-", "");
        Integer partnerId = defaultPartnerId; // 설정파일 주입값(기본 3). localhost 등 환경별로 application-*.properties에서 설정

        String guestToken = jwtTokenProvider.createGuestToken(guestId, partnerId, request.getClientIp());
        LocalDateTime expireDate = LocalDateTime.now().plusDays(30);

        GuestTokenResponse.GuestTokenInfo guestTokenInfo = new GuestTokenResponse.GuestTokenInfo();
        guestTokenInfo.setGuestId(guestId);
        guestTokenInfo.setPartnerId(partnerId);
        guestTokenInfo.setGuestToken(guestToken);
        guestTokenInfo.setSubDomain(request.getSubDomain());
        guestTokenInfo.setClientIp(request.getClientIp());
        guestTokenInfo.setUserAgent(request.getUserAgent());
        guestTokenInfo.setDeviceType(request.getDeviceType());
        guestTokenInfo.setOs(request.getOs());
        guestTokenInfo.setBrowser(request.getBrowser());
        guestTokenInfo.setRefererUrl(request.getRefererUrl());
        guestTokenInfo.setUtmSource(request.getUtmSource());
        guestTokenInfo.setUtmMedium(request.getUtmMedium());
        guestTokenInfo.setUtmCampaign(request.getUtmCampaign());
        guestTokenInfo.setFbclid(request.getFbclid());
        guestTokenInfo.setUtmContent(request.getUtmContent());  // ← 추가
        guestTokenInfo.setCurrentUrl(request.getCurrentUrl());
        guestTokenInfo.setExpireDate(expireDate);

        guestTokenDao.insertGuestToken(guestTokenInfo);

        return guestTokenInfo;
    }
    /**
     * guestId 로 GuestToken 엔티티 조회
     */
    public com.shop.core.entity.GuestToken findByGuestId(String guestId) {
        return guestTokenDao.selectGuestTokenByGuestId(guestId);
    }

    /**
     * Rate Limiting 체크
     */
    public boolean checkRateLimit(String guestId) {
        String minuteKey = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));

        GuestRateLimit param = GuestRateLimit.builder()
                .guestId(guestId)
                .minuteKey(minuteKey)
                .build();

        // 동시 요청 레이스 컨디션 방지: 원자적 upsert 후 카운트 확인
        guestRateLimitDao.insertRateLimit(param);

        GuestRateLimit current = guestRateLimitDao.selectRateLimit(param);
        return current.getCount() <= RATE_LIMIT_COUNT;
    }
}
