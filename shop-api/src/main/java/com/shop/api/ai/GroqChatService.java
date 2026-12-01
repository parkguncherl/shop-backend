package com.shop.api.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shop.core.ai.vo.AiChatRequest;
import com.shop.core.biz.partner.dao.PartnerDao;
import com.shop.core.biz.partner.vo.response.PartnerResponse;
import com.shop.core.frontWeb.dao.ProductDao;
import com.shop.core.frontWeb.vo.request.ProductRequest;
import com.shop.core.frontWeb.vo.response.ProductResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Groq(OpenAI 호환 API) 상품 안내 챗봇.
 * Spring AI 의존성(CVE-2026-59337 등, 1.x OSS 패치 없음)을 제거하고 RestClient로 직접 호출한다.
 * 설정 키는 기존 spring.ai.openai.* 를 그대로 사용한다.
 */
@Slf4j
@Service
public class GroqChatService {

    private static final String CHAT_COMPLETIONS_PATH = "/v1/chat/completions";
    /** 기존 Spring AI(OpenAI) 기본값과 동일하게 유지 */
    private static final double TEMPERATURE = 0.7;

    private final ProductDao productDao;
    private final PartnerDao partnerDao;
    private final RestClient groqClient;
    private final String model;

    public GroqChatService(ProductDao productDao,
                           PartnerDao partnerDao,
                           @Value("${spring.ai.openai.base-url}") String baseUrl,
                           @Value("${spring.ai.openai.api-key}") String apiKey,
                           @Value("${spring.ai.openai.chat.options.model}") String model) {
        this.productDao = productDao;
        this.partnerDao = partnerDao;
        this.model = model;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(60));

        this.groqClient = RestClient.builder()
            .requestFactory(factory)
            .baseUrl(baseUrl)
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
            .build();
    }

    public String chat(AiChatRequest.ProductChat req, Integer partnerId) {
        ProductResponse.ProductDetail product = fetchProduct(req.getProductId(), partnerId);
        PartnerResponse.Select partner = partnerId != null ? partnerDao.selectPartnerDet(partnerId) : null;
        String systemPrompt = buildSystemPrompt(product, partner);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        if (req.getMessages() != null) {
            req.getMessages().forEach(m -> messages.add(Map.of(
                "role", "user".equals(m.getRole()) ? "user" : "assistant",
                "content", Objects.toString(m.getContent(), ""))));
        }

        ChatCompletion response = groqClient.post()
            .uri(CHAT_COMPLETIONS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of(
                "model", model,
                "temperature", TEMPERATURE,
                "messages", messages))
            .retrieve()
            .body(ChatCompletion.class);

        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().get(0).message() == null) {
            return null;
        }
        return response.choices().get(0).message().content();
    }

    /** OpenAI 호환 chat/completions 응답 중 필요한 필드만 매핑 (Jackson 버전과 무관) */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatCompletion(List<Choice> choices) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(ChoiceMessage message) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChoiceMessage(String content) {}

    private ProductResponse.ProductDetail fetchProduct(Integer productId, Integer partnerId) {
        ProductRequest.ProductDetailParam param = new ProductRequest.ProductDetailParam();
        param.setProductId(productId);
        param.setPartnerId(partnerId);
        ProductResponse.ProductDetail detail = productDao.selectProductDetail(param);
        if (detail != null) {
            detail.setDetList(productDao.selectProductDetList(param));
        }
        return detail;
    }

    private String buildSystemPrompt(ProductResponse.ProductDetail product, PartnerResponse.Select partner) {
        StringBuilder sb = new StringBuilder();

        if (partner != null && partner.getAiStudyText() != null && !partner.getAiStudyText().isBlank()) {
            sb.append(partner.getAiStudyText()).append("\n\n");
        }

        if (partner != null && partner.getAiStudyProdDetailText() != null && !partner.getAiStudyProdDetailText().isBlank()) {
            sb.append(partner.getAiStudyProdDetailText()).append("\n\n");
        }

        if (product == null) {
            sb.append("당신은 쇼핑몰 상품 안내 AI 어시스턴트입니다. 친절하고 간결하게 답변해주세요.");
            return sb.toString();
        }

        sb.append("아래 상품 정보를 바탕으로 고객의 질문에 친절하고 간결하게 답변해주세요.\n\n");
        sb.append("=== 상품 정보 ===\n");
        sb.append("상품명: ").append(nvl(product.getProdNm())).append("\n");
        sb.append("판매가: ").append(product.getSellAmt() != null ? product.getSellAmt().toPlainString() + "원" : "-").append("\n");
        if (product.getDiscountRate() != null && product.getDiscountRate().intValue() > 0) {
            sb.append("할인율: ").append(product.getDiscountRate().toPlainString()).append("%\n");
        }
        sb.append("구성: ").append(nvl(product.getComposition())).append("\n");

        if (product.getDetList() != null && !product.getDetList().isEmpty()) {
            sb.append("\n=== 옵션(컬러/사이즈/재고) ===\n");
            for (ProductResponse.ProductDetInfo det : product.getDetList()) {
                sb.append("- ").append(nvl(det.getProductDetColor()))
                  .append(" / ").append(nvl(det.getProductDetSize()))
                  .append(" : 재고 ").append(det.getStock() != null ? det.getStock() : 0).append("개\n");
            }
        }

        sb.append("\n재고가 0인 옵션은 현재 구매 불가임을 안내해주세요. 상품 정보에 없는 내용은 추측하지 말고 '정확한 정보는 고객센터에 문의해주세요'라고 안내해주세요.");
        return sb.toString();
    }

    private String nvl(String value) {
        return value != null ? value : "-";
    }
}
