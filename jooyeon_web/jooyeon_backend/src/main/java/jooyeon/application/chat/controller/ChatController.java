package jooyeon.application.chat.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jooyeon.application.chat.dto.response.ChatbotResponseDto;
import jooyeon.application.kis.service.KisQuoteClient;
import jooyeon.application.trading.dto.request.OfferRequestDto;
import jooyeon.application.trading.service.TradingService;
import jooyeon.common.external.fastapi.FastApiClient;
import jooyeon.config.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Chat Proxy")
public class ChatController {

    private final FastApiClient fastApiClient;
    private final TradingService tradingService;
    private final KisQuoteClient kisQuoteClient;

    @Operation(
            summary = "FastAPI 챗봇 요청 프록시",
            description = "챗봇의 응답 유형(response_type)이 'order'일 경우, 실제 주문을 실행합니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(example = "{\"message\":\"안녕\"}")
                    )
            )
    )
    @PostMapping(
            value = "/chatbot",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<ChatbotResponseDto> chatbot(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody Map<String, Object> body
    ) {
        ChatbotResponseDto response = fastApiClient.chatbot(body);

        if ("order".equals(response.getResponseType()) && response.getOrder() != null) {
            try {
                handleOrder(user, response.getOrder());

                // Add success message to the response
                ChatbotResponseDto.OrderDto orderInfo = response.getOrder();
                String orderType = "buy".equals(orderInfo.getOrderType()) ? "매수" : "매도";
                String successMessage = String.format("%s %d주 %s 주문이 정상적으로 요청되었습니다.",
                        orderInfo.getStockName(), orderInfo.getQuantity(), orderType);
                response.setMessage(successMessage);

            } catch (IllegalArgumentException | IllegalStateException e) {
                // If order fails, return a new response dto with error message
                return ResponseEntity.ok(
                        ChatbotResponseDto.builder()
                                .responseType("error")
                                .message("주문 처리 중 오류가 발생했습니다: " + e.getMessage())
                                .build()
                );
            }
        }

        return ResponseEntity.ok(response);
    }

    private void handleOrder(CustomUserDetails user, ChatbotResponseDto.OrderDto orderDto) {
        Long price;
        boolean isMarket = false;
        if (orderDto.getPrice() != null && orderDto.getPrice() > 0) {
            price = orderDto.getPrice().longValue();
        } else {
            isMarket = true;
            Long currentPrice = kisQuoteClient.getCurrentPrice(orderDto.getStockCode());
            if (currentPrice == null) {
                throw new IllegalStateException("주문 가격을 결정할 수 없습니다. (현재가 조회 실패)");
            }

            if (Objects.equals(orderDto.getOrderType(), "buy")) {
                price = (long) (currentPrice * 1.001);
            } else if (Objects.equals(orderDto.getOrderType(), "sell")) {
                price = (long) (currentPrice * 0.999);
            } else {
                // This case should not happen based on the chatbot response structure
                throw new IllegalArgumentException("알 수 없는 주문 유형입니다.");
            }
        }

        OfferRequestDto offerRequest = new OfferRequestDto(
                orderDto.getStockCode(),
                orderDto.getQuantity(),
                price,
                isMarket
        );

        if (Objects.equals(orderDto.getOrderType(), "buy")) {
            tradingService.placeBuy(user.getUserId(), offerRequest);
        } else if (Objects.equals(orderDto.getOrderType(), "sell")) {
            tradingService.placeSell(user.getUserId(), offerRequest);
        }
    }
}