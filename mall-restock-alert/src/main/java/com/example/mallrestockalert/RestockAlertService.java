package com.example.mallrestockalert;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class RestockAlertService {


    private final RestockSubscriptionRepository subscriptionRepository;
    private final RestockNotificationRepository notificationRepository;
    private final AlertSettingRepository settingRepository;
    private final EmailSender emailSender;
    private final Clock clock;

    public RestockAlertService(RestockSubscriptionRepository subscriptionRepository,
                               RestockNotificationRepository notificationRepository,
                               AlertSettingRepository settingRepository,
                               EmailSender emailSender,
                               Clock clock) {
        this.subscriptionRepository = subscriptionRepository;
        this.notificationRepository = notificationRepository;
        this.settingRepository = settingRepository;
        this.emailSender = emailSender;
        this.clock = clock;
    }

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
                LocalDateTime.now(clock),
                null
        );
        return subscriptionRepository.save(subscription);
    }

    /**
     * StockRestocked 이벤트 수신 시 호출.
     * 자동 발송 모드이고 입고 후 재고가 최소 발송 기준 이상이면 대기 중인 신청자에게 이메일을 보낸다.
     */
    @Transactional
    public int sendRestockAlerts(String optionId, Integer quantity) {
        AlertSetting setting = getSettings();
        int stock = quantity == null ? 0 : quantity;
        if (!AlertSetting.MODE_AUTO.equals(setting.getSendMode())) {
            log.info("[ALERT] manual mode - optionId={} waits for operator", optionId);
            return 0;
        }
        if (stock < setting.getMinStock()) {
            log.info("[ALERT] stock {} < min {} - optionId={} not sent", stock, setting.getMinStock(), optionId);
            return 0;
        }
        return send(optionId, stock, setting);
    }

    /** 운영자가 '발송' 버튼을 눌렀을 때 (현재 재고 기준, 발송 대상 설정 적용) */
    @Transactional
    public int sendManually(String optionId, int currentStock) {
        if (currentStock <= 0) {
            throw new IllegalStateException("재고가 0개인 옵션은 발송할 수 없습니다. 먼저 입고하세요.");
        }
        return send(optionId, currentStock, getSettings());
    }

    private int send(String optionId, int stock, AlertSetting setting) {
        List<RestockSubscription> targets =
                subscriptionRepository.findAllByOptionIdAndStatusOrderByCreatedAtAsc(optionId, SubscriptionStatus.WAITING);
        if (AlertSetting.TARGET_FIFO.equals(setting.getTargetMode()) && targets.size() > stock) {
            targets = targets.subList(0, stock);
        }

        int sent = 0;
        for (RestockSubscription s : targets) {
            RestockNotification n = new RestockNotification();
            n.setSubscriptionId(s.getId());
            n.setOptionId(s.getOptionId());
            n.setProductName(s.getProductName());
            n.setCustomerName(s.getCustomerName());
            n.setContact(s.getContact());
            n.setChannel(AlertSetting.CHANNEL_EMAIL);
            n.setSentAt(LocalDateTime.now(clock));
            String body = buildMessage(s, stock);
            n.setMessage(body);
            try {
                boolean real = emailSender.send(s.getContact(), subject(), body);
                n.setSimulated(!real);
                n.setResult(RestockNotification.RESULT_SENT);
                s.setStatus(SubscriptionStatus.SENT);
                s.setNotifiedAt(n.getSentAt());
                subscriptionRepository.save(s);
                sent++;
            } catch (RuntimeException ex) {
                // 실패한 신청은 WAITING으로 남겨 다시 발송할 수 있게 한다
                n.setResult(RestockNotification.RESULT_FAILED);
                n.setSimulated(false);
                String reason = String.valueOf(ex.getMessage());
                n.setErrorMessage(reason.length() > 300 ? reason.substring(0, 300) : reason);
                log.warn("[ALERT] email failed to {} : {}", s.getContact(), reason);
            }
            notificationRepository.save(n);
        }
        return sent;
    }

    public static String subject() {
        return "[MSA 의류몰] 기다리시던 상품이 재입고되었어요!";
    }

    /** 화면의 '메시지 미리보기'와 같은 내용 */
    public static String buildMessage(RestockSubscription s, int stock) {
        return "기다리시던 상품이 재입고되었어요!\n"
                + s.getCustomerName() + "님, 신청하신 상품이 입고되었습니다.\n\n"
                + "상품명: " + s.getProductName() + "\n"
                + "옵션: " + s.getSize() + " / " + s.getColor() + "\n"
                + "현재 재고: " + stock + "개\n\n"
                + "준비된 수량 소진 시 다시 품절될 수 있습니다.";
    }

    @Transactional(readOnly = true)
    public AlertSetting getSettings() {
        return settingRepository.findById(AlertSetting.SINGLE_ID).orElseGet(AlertSetting::defaults);
    }

    @Transactional
    public AlertSetting saveSettings(String sendMode, Integer minStock, String targetMode) {
        if (!AlertSetting.MODE_AUTO.equals(sendMode) && !AlertSetting.MODE_MANUAL.equals(sendMode)) {
            throw new IllegalArgumentException("sendMode는 AUTO 또는 MANUAL 입니다.");
        }
        if (!AlertSetting.TARGET_ALL.equals(targetMode) && !AlertSetting.TARGET_FIFO.equals(targetMode)) {
            throw new IllegalArgumentException("targetMode는 ALL 또는 FIFO 입니다.");
        }
        if (minStock == null || minStock < 1 || minStock > 100) {
            throw new IllegalArgumentException("최소 발송 기준 재고는 1~100 사이여야 합니다.");
        }
        return settingRepository.save(new AlertSetting(AlertSetting.SINGLE_ID, sendMode, minStock, targetMode,
                AlertSetting.CHANNEL_EMAIL));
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
