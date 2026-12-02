package com.example.mallrestockalert;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class RestockAlertService {

    private final RestockSubscriptionRepository subscriptionRepository;
    private final RestockNotificationRepository notificationRepository;

    @Transactional
    public RestockSubscription subscribe(ProductClient.OptionResponse option, String customerName, String contact) {
        if (option.quantity() > 0) {
            throw new IllegalStateException("재고가 있는 옵션은 알림 신청할 수 없습니다. (현재 " + option.quantity() + "개)");
        }
        if (subscriptionRepository.existsByOptionIdAndContactAndStatus(option.optionId(), contact, SubscriptionStatus.WAITING)) {
            throw new IllegalStateException("이미 알림 신청한 옵션입니다.");
        }
        RestockSubscription subscription = new RestockSubscription(
                null,
                option.optionId(),
                option.productId(),
                option.productName(),
                option.size(),
                option.color(),
                customerName,
                contact,
                SubscriptionStatus.WAITING,
                LocalDateTime.now(),
                null
        );
        return subscriptionRepository.save(subscription);
    }

    /** StockRestocked 이벤트 수신 시 해당 옵션의 대기 중인 신청자에게 자동 발송 */
    @Transactional
    public int sendRestockAlerts(String optionId, Integer quantity) {
        List<RestockSubscription> waiting =
                subscriptionRepository.findAllByOptionIdAndStatus(optionId, SubscriptionStatus.WAITING);

        for (RestockSubscription s : waiting) {
            String message = String.format("[재입고 알림] %s님, 신청하신 %s (%s / %s) 상품이 재입고되었습니다. (재고 %d개)",
                    s.getCustomerName(), s.getProductName(), s.getSize(), s.getColor(),
                    quantity == null ? 0 : quantity);

            notificationRepository.save(new RestockNotification(
                    null,
                    s.getId(),
                    s.getOptionId(),
                    s.getCustomerName(),
                    s.getContact(),
                    message,
                    LocalDateTime.now()
            ));

            s.setStatus(SubscriptionStatus.SENT);
            s.setNotifiedAt(LocalDateTime.now());
            subscriptionRepository.save(s);

            log.info("[ALERT] sent to {} : {}", s.getContact(), message);
        }
        return waiting.size();
    }

    @Transactional(readOnly = true)
    public List<RestockSubscription> findAllSubscriptions() {
        return subscriptionRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<RestockNotification> findAllNotifications() {
        return notificationRepository.findTop200ByOrderBySentAtDesc();
    }
}
